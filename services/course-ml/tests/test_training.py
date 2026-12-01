"""Ciclo de vida dos treinamentos (em processo) e persistencia do artifacto."""

import time
from pathlib import Path

import pytest

from app.domain.dataset import load_courses
from app.domain.training import FORMATO_DO_ARTEFATO, treinar
from app.infra.db import Database
from app.infra.jobs import GerenciadorTreinamentos
from app.infra.model_store import EstadoModelo, carregar_modelo, salvar_modelo
from app.settings import Settings
from tests.conftest import CATALOGO, escrever_csv


def aguardar(client, job_id, chave, estados_finais=("DONE", "FAILED"), timeout=20.0):
    limite = time.time() + timeout
    while time.time() < limite:
        job = client.get(f"/trainings/{job_id}", headers=chave).json()
        if job["status"] in estados_finais:
            return job
        time.sleep(0.02)
    raise AssertionError(f"job nao terminou: {job}")


def test_ciclo_queued_running_done_com_artifacto(client, chave, tmp_path):
    artifacto = tmp_path / "data" / "model.joblib"
    baseline = carregar_modelo(artifacto)
    assert baseline is not None and baseline.baseline is True

    r = client.post("/trainings", headers=chave)
    assert r.status_code == 202
    corpo = r.json()
    assert set(corpo) == {"job_id", "status", "solicitado_em"}
    assert corpo["status"] == "QUEUED" and len(corpo["job_id"]) == 36
    assert r.headers["location"] == f"/trainings/{corpo['job_id']}"

    imediato = client.get(f"/trainings/{corpo['job_id']}", headers=chave).json()
    assert imediato["status"] in ("QUEUED", "RUNNING", "DONE")
    assert set(imediato) == {"job_id", "status", "solicitado_em", "concluido_em", "detalhe", "aluno_id"}

    job = aguardar(client, corpo["job_id"], chave)
    assert job["status"] == "DONE"
    assert job["concluido_em"] is not None
    assert "n_itens=8" in job["detalhe"] and "n_sinais=0" in job["detalhe"]

    modelo = carregar_modelo(artifacto)
    assert modelo is not None and modelo.baseline is False and len(modelo.cursos) == 8
    assert client.get("/health").json() == {"status": "ok", "modelo": "pronto"}

    listagem = client.get("/trainings", headers=chave).json()
    assert [j["job_id"] for j in listagem] == [corpo["job_id"]]
    assert client.get("/trainings", params={"aluno_id": "ninguem"}, headers=chave).json() == []


def test_treinamento_desconhecido_404(client, chave):
    assert client.get("/trainings/nao-existe", headers=chave).status_code == 404


def test_status_publicados_em_cada_transicao(tmp_path):
    db = Database(tmp_path / "t.db")
    estado = EstadoModelo(treinar([], baseline=True))
    caminho = tmp_path / "modelo.joblib"
    publicados = []

    def lento():
        time.sleep(0.05)
        return treinar([], baseline=False)

    jobs = GerenciadorTreinamentos(db, estado, caminho, lento, ao_mudar_status=lambda j: publicados.append(j.status))
    try:
        job = jobs.criar("job-1", "aluno-1")
        assert job.status == "QUEUED" and job.aluno_id == "aluno-1"
        deadline = time.time() + 5
        while jobs.obter("job-1").status != "DONE" and time.time() < deadline:
            time.sleep(0.01)
    finally:
        jobs.fechar()
    final = jobs.obter("job-1")
    assert final.status == "DONE" and final.concluido_em and final.detalhe.startswith("var_explicada=n/a")
    assert publicados == ["QUEUED", "RUNNING", "DONE"]
    assert caminho.exists() and estado.rotulo_modelo == "pronto"
    assert [j.job_id for j in db.listar_treinamentos("aluno-1")] == ["job-1"]


def test_treinamento_que_falha_vira_failed(tmp_path):
    db = Database(tmp_path / "t.db")
    estado = EstadoModelo(treinar([], baseline=True))
    publicados = []

    def explode():
        raise RuntimeError("dataset sumiu")

    jobs = GerenciadorTreinamentos(
        db, estado, tmp_path / "m.joblib", explode, ao_mudar_status=lambda j: publicados.append(j.status)
    )
    try:
        jobs.criar("job-2")
        deadline = time.time() + 5
        while jobs.obter("job-2").status != "FAILED" and time.time() < deadline:
            time.sleep(0.01)
    finally:
        jobs.fechar()
    job = jobs.obter("job-2")
    assert job.status == "FAILED" and job.concluido_em and "RuntimeError: dataset sumiu" in job.detalhe
    assert publicados == ["QUEUED", "RUNNING", "FAILED"]
    assert estado.rotulo_modelo == "baseline"  # modelo anterior continua valendo


def test_job_id_repetido_e_idempotente(tmp_path):
    db = Database(tmp_path / "t.db")
    estado = EstadoModelo(treinar([], baseline=True))
    jobs = GerenciadorTreinamentos(db, estado, None, lambda: treinar([], baseline=False))
    try:
        primeiro = jobs.criar("mesmo-id")
        segundo = jobs.criar("mesmo-id")
    finally:
        jobs.fechar()
    assert primeiro.job_id == segundo.job_id
    assert len(db.listar_treinamentos()) == 1


def test_metricas_do_treinamento_com_catalogo(csv_caminho):
    from app.domain.dataset import load_courses
    from app.domain.signals import Sinal, TipoSinal

    cursos = load_courses(csv_caminho)
    treinado = treinar(cursos, [Sinal("a", 0, TipoSinal.DETALHE), Sinal("a", 999, TipoSinal.DETALHE)])
    assert treinado.metricas["n_itens"] == 8
    assert treinado.metricas["n_sinais"] == 2 and treinado.metricas["n_sinais_usados"] == 1
    assert 0 < treinado.metricas["var_explicada"] <= 1
    assert treinado.recomendador.modelo_conteudo.n_componentes == 7


def test_data_dir_nao_gravavel_mantem_api_no_ar(tmp_path, csv_caminho, monkeypatch):
    import os

    from fastapi.testclient import TestClient

    from app.main import create_app

    if os.geteuid() == 0:
        pytest.skip("root escreve em qualquer lugar")
    proibido = tmp_path / "proibido"
    proibido.mkdir()
    proibido.chmod(0o500)
    try:
        app = create_app(
            Settings(ml_data_dir=proibido, ml_dataset_path=csv_caminho, ml_internal_key="k", rabbitmq_url="")
        )
        with TestClient(app) as c:
            assert c.get("/health").json()["status"] == "ok"
            r = c.post("/trainings", headers={"X-Internal-Key": "k"})
            job = aguardar(c, r.json()["job_id"], {"X-Internal-Key": "k"})
            assert job["status"] == "DONE"
    finally:
        proibido.chmod(0o700)


def test_artifacto_existente_e_reaproveitado_na_inicializacao(tmp_path, csv_caminho):
    from fastapi.testclient import TestClient

    from app.main import create_app

    data_dir = tmp_path / "dados"
    for _ in range(2):
        app = create_app(
            Settings(ml_data_dir=data_dir, ml_dataset_path=csv_caminho, ml_internal_key="k", rabbitmq_url="")
        )
        with TestClient(app):
            pass
    assert Path(data_dir / "model.joblib").exists()
    assert Path(data_dir / "model.joblib").stat().st_size > 0


def test_validacoes_de_settings():
    with pytest.raises(ValueError):
        Settings(ml_id_policy="xpto")
    with pytest.raises(ValueError):
        Settings(ml_svd_components=0)
    assert Settings(ml_id_policy="indice").ml_id_policy == "indice"


def test_artefato_de_formato_antigo_e_descartado(tmp_path):
    cursos = load_courses(escrever_csv(tmp_path / "c.csv", CATALOGO))
    treinado = treinar(cursos)
    caminho = salvar_modelo(treinado, tmp_path / "model.joblib")
    assert carregar_modelo(caminho).formato == FORMATO_DO_ARTEFATO

    treinado.formato = 1  # simulando um artifacto anterior ao indice de RAG
    salvar_modelo(treinado, caminho)
    assert carregar_modelo(caminho) is None
