"""Testes de API via FastAPI TestClient (httpx). Sem broker, sem rede."""


def test_health(client):
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json() == {"status": "ok", "modelo": "baseline"}


def test_recomendacao_cold_start(client):
    r = client.get("/recommendations/aluno-sem-sinais", params={"limit": 3})
    assert r.status_code == 200
    corpo = r.json()
    assert corpo["estrategia"] == "RATING"
    assert [i["curso_id"] for i in corpo["itens"]] == [4, 5, 6]
    primeiro = corpo["itens"][0]
    assert primeiro == {
        "curso_id": 4,
        "titulo": "Biologia Celular",
        "categoria": "Saúde",
        "rating": 4.8,
        "motivo": "Bem avaliado por quem cursou",
        "origem": "rating",
    }


def test_limite_padrao_e_exclusao(client):
    corpo = client.get("/recommendations/x").json()
    assert len(corpo["itens"]) == 3
    corpo = client.get("/recommendations/x", params={"limit": 8, "exclude": "4,5"}).json()
    ids = [i["curso_id"] for i in corpo["itens"]]
    assert len(ids) == 6 and not {4, 5} & set(ids)
    corpo = client.get("/recommendations/x", params={"exclude": "4, 5, ,"}).json()
    assert not {4, 5} & {i["curso_id"] for i in corpo["itens"]}


def test_parametros_invalidos(client):
    assert client.get("/recommendations/x", params={"limit": 0}).status_code == 422
    assert client.get("/recommendations/x", params={"limit": 101}).status_code == 422
    assert client.get("/recommendations/x", params={"exclude": "abc"}).status_code == 422


def test_com_sinais_passa_a_usar_conteudo(client, chave):
    for s in [
        {"aluno_id": "a1", "curso_id": 0, "tipo": "MATRICULA"},
        {"aluno_id": "a1", "curso_id": 1, "tipo": "CONCLUIDO"},
    ]:
        assert client.post("/internal/signals", json=s, headers=chave).status_code == 204
    corpo = client.get("/recommendations/a1", params={"exclude": "0,1", "limit": 2}).json()
    assert corpo["estrategia"] == "CONTEUDO"
    assert [i["curso_id"] for i in corpo["itens"]] == [2, 3]
    assert corpo["itens"][0]["motivo"] == "Parecido com cursos que você cursou"
    # Outro aluno continua em cold start.
    assert client.get("/recommendations/a2").json()["estrategia"] == "RATING"


def test_sinal_e_idempotente_e_usa_avaliacao(client, chave):
    corpo = {"aluno_id": "a1", "curso_id": 0, "tipo": "MATRICULA"}
    for _ in range(3):
        assert client.post("/internal/signals", json=corpo, headers=chave).status_code == 204
    assert client.post("/internal/signals", json={**corpo, "avaliacao": 5}, headers=chave).status_code == 204
    sinais = client.app.state.db.listar_sinais("a1")
    assert [(s.curso_id, s.tipo.value, s.avaliacao) for s in sinais] == [(0, "MATRICULA", 5)]


def test_sinal_invalido(client, chave):
    url = "/internal/signals"
    assert (
        client.post(url, json={"aluno_id": "a", "curso_id": 0, "tipo": "AVALIACAO"}, headers=chave).status_code == 422
    )
    assert (
        client.post(
            url, json={"aluno_id": "a", "curso_id": 0, "tipo": "AVALIACAO", "avaliacao": 6}, headers=chave
        ).status_code
        == 422
    )
    assert client.post(url, json={"aluno_id": "a", "curso_id": 0, "tipo": "GOSTEI"}, headers=chave).status_code == 422
    assert client.post(url, json={"aluno_id": "", "curso_id": 0, "tipo": "DETALHE"}, headers=chave).status_code == 422


def test_rotas_internas_exigem_chave(client):
    sem = {"X-Internal-Key": "errada"}
    for headers in ({}, sem):
        assert (
            client.post(
                "/internal/signals", json={"aluno_id": "a", "curso_id": 0, "tipo": "DETALHE"}, headers=headers
            ).status_code
            == 401
        )
        assert client.post("/trainings", headers=headers).status_code == 401
        assert client.get("/trainings", headers=headers).status_code == 401
        assert client.get("/trainings/abc", headers=headers).status_code == 401
    assert client.get("/health").status_code == 200
    assert client.get("/recommendations/a").status_code == 200


def test_sem_chave_configurada_nada_e_acessivel(tmp_path, csv_caminho):
    from fastapi.testclient import TestClient

    from app.main import create_app
    from app.settings import Settings

    settings = Settings(ml_data_dir=tmp_path / "data", ml_dataset_path=csv_caminho, ml_internal_key="", rabbitmq_url="")
    with TestClient(create_app(settings)) as c:
        assert c.post("/trainings", headers={"X-Internal-Key": ""}).status_code == 401
        assert c.post("/trainings", headers={"X-Internal-Key": "qualquer"}).status_code == 401


def test_rating_nulo_vira_json_null(tmp_path):
    from tests.conftest import CATALOGO, criar_app, escrever_csv

    linhas = CATALOGO + [(30, "Sem nota", "Saúde", "s", "celula", "", "")]
    caminho = escrever_csv(tmp_path / "c.csv", linhas)
    with criar_app(tmp_path, caminho) as c:
        itens = c.get("/recommendations/x", params={"limit": 20}).json()["itens"]
    sem_nota = [i for i in itens if i["curso_id"] == 8][0]
    assert sem_nota["rating"] is None
