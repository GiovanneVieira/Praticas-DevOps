"""RAG (RF03): recuperacao nos documentos institucionais e o efeito na recomendacao."""

from __future__ import annotations

import pathlib
import tempfile

import pytest

from app.domain.dataset import load_courses
from app.domain.rag import (
    ESTRATEGIA_RAG,
    IndiceRag,
    carregar_documentos,
    cursos_citados,
    dividir_documento,
    normalizar,
)
from app.domain.recommender import ESTRATEGIA_CONTEUDO, ESTRATEGIA_RATING, Recomendador, ajustar_modelo_conteudo
from tests.conftest import CATALOGO, criar_app, escrever_csv

# Cursos do catalogo de teste (ids posicionais): 0-3 Programacao, 4-5 Saude, 6-7 Negocios.
DOCUMENTOS = {
    "Política de Liderança.md": (
        "# Política de Liderança\n\n"
        "## Primeira liderança\n\n"
        "Quem assume a primeira equipe começa por Java Web e depois faz Java OO, "
        "para entender sistemas antes de liderar times de tecnologia.\n\n"
        "## Avaliação\n\n"
        "A avaliação de 1 a 5 dada pelo colaborador alimenta o recomendador da plataforma.\n"
    ),
    "Trilha de Saúde.md": (
        "# Trilha de Saúde\n\n"
        "## Fundamentos\n\n"
        "O curso Biologia Celular é obrigatório para quem vai atuar com saúde. "
        "Anatomia Humana é a sequência recomendada.\n"
    ),
}


@pytest.fixture
def pasta_documentos(tmp_path):
    pasta = tmp_path / "documentos"
    pasta.mkdir()
    for nome, texto in DOCUMENTOS.items():
        (pasta / nome).write_text(texto, encoding="utf-8")
    return pasta


@pytest.fixture
def cursos(tmp_path):
    return load_courses(escrever_csv(tmp_path / "c.csv", CATALOGO))


def test_dividir_documento_gera_trechos_com_secao():
    trechos = dividir_documento("Doc", DOCUMENTOS["Política de Liderança.md"])

    assert [t.secao for t in trechos] == ["Primeira liderança", "Avaliação"]
    assert all(t.documento == "Doc" for t in trechos)
    assert "Java Web" in trechos[0].texto


def test_carregar_documentos_usa_o_titulo_como_nome(pasta_documentos):
    trechos = carregar_documentos(pasta_documentos)

    assert {t.documento for t in trechos} == {"Política de Liderança", "Trilha de Saúde"}
    assert len(trechos) == 3


def test_normalizar_ignora_acentos_e_caixa():
    assert normalizar("  Métodos   Ágeis ") == "metodos ageis"


def test_cursos_citados_exige_titulo_com_duas_palavras_no_minimo(cursos):
    assert cursos_citados("faça Java Web agora", cursos) == [3]
    assert cursos_citados("curso de Java OO", cursos) == [2]
    assert cursos_citados("Java OO antes de Java Web", cursos) == [2, 3]  # ordem do texto
    assert cursos_citados("python para iniciantes é legal", cursos) == [0]  # 3 palavras
    assert cursos_citados("aprenda java", cursos) == []  # uma palavra nao e titulo de curso


def test_busca_devolve_trechos_parecidos_e_os_cursos_citados(cursos, pasta_documentos):
    indice = IndiceRag(carregar_documentos(pasta_documentos), cursos)

    passagens = indice.buscar("quero liderar um time de tecnologia", k=2)

    assert passagens, "ha um trecho de lideranca"
    assert passagens[0].trecho.documento == "Política de Liderança"
    assert passagens[0].cursos == (3, 2)  # Java Web aparece antes de Java OO no trecho
    assert passagens[0].score > 0
    assert indice.n_cursos_citados == 4  # Java Web, Java OO, Biologia Celular, Anatomia Humana


def test_busca_sem_consulta_ou_indice_vazio(cursos, tmp_path):
    assert IndiceRag([], cursos).buscar("qualquer coisa") == []
    indice = IndiceRag(carregar_documentos(tmp_path), cursos)  # pasta sem .md
    assert indice.pronto is False
    assert indice.buscar("qualquer coisa") == []


def test_recomendacao_coloca_curso_do_documento_relevante_primeiro(cursos, pasta_documentos):
    rec = Recomendador(cursos, ajustar_modelo_conteudo(cursos), carregar_documentos(pasta_documentos))
    interesse = {2: 3.0, 3: 3.0}  # interagiu com os cursos de Java

    # so o perfil (sem interesse explicito): a estrategia de conteudo atende, e os
    # trechos recuperados nao reordenam (a consulta por perfil e generica demais)
    so_perfil = rec.recomendar(interesse, limit=4)
    assert so_perfil.estrategia == ESTRATEGIA_CONTEUDO
    assert all(i.origem != "documento" for i in so_perfil.itens)
    assert rec.recuperar_documentos(interesse)[0].trecho.documento == "Política de Liderança"

    # com interesse explicito: os cursos citados no documento topo vem primeiro
    resultado = rec.recomendar(interesse, limit=4, interesse="quero programar em java")
    assert resultado.estrategia == ESTRATEGIA_RAG
    citados = [i for i in resultado.itens if i.origem == "documento"]
    assert [i.curso.id for i in citados] == [3, 2], "citados do documento topo, na ordem do documento"
    assert all(i.motivo.startswith("Citado no documento «") for i in citados)
    assert len(resultado.itens) == 4

    # com os cursos citados ja matriculados, nada do documento resta: estrategia de base
    sem_citados = rec.recomendar(interesse, limit=4, exclude={2, 3}, interesse="quero programar em java")
    assert sem_citados.estrategia != ESTRATEGIA_RAG
    assert all(i.origem != "documento" for i in sem_citados.itens)


def test_sem_documentos_o_comportamento_e_o_antigo(cursos, tmp_path):
    rec = Recomendador(cursos, ajustar_modelo_conteudo(cursos), [])

    assert rec.recomendar({0: 3.0}, limit=3).estrategia == ESTRATEGIA_CONTEUDO
    assert rec.recomendar({}, limit=3).estrategia == ESTRATEGIA_RATING


def test_interesse_livre_ativa_o_rag_mesmo_sem_historico(cursos, pasta_documentos):
    rec = Recomendador(cursos, ajustar_modelo_conteudo(cursos), carregar_documentos(pasta_documentos))

    sem_interesse = rec.recomendar({}, limit=3)
    com_interesse = rec.recomendar({}, limit=3, interesse="vou trabalhar com biologia e saúde")

    assert sem_interesse.estrategia == ESTRATEGIA_RATING
    assert com_interesse.estrategia == ESTRATEGIA_RAG
    assert {i.curso.id for i in com_interesse.itens[:2]} == {4, 5}


def test_perfis_diferentes_recuperam_documentos_diferentes(cursos, pasta_documentos):
    rec = Recomendador(cursos, ajustar_modelo_conteudo(cursos), carregar_documentos(pasta_documentos))
    java = rec.recuperar_documentos({2: 3.0, 3: 3.0})
    saude = rec.recuperar_documentos({4: 3.0, 5: 3.0})

    assert java[0].trecho.documento == "Política de Liderança"
    assert saude[0].trecho.documento == "Trilha de Saúde"


def test_api_expoe_a_busca_e_a_origem(cursos, tmp_path, csv_caminho):
    pasta = tmp_path / "documentos"
    pasta.mkdir()
    for nome, texto in DOCUMENTOS.items():
        (pasta / nome).write_text(texto, encoding="utf-8")
    with criar_app(tmp_path, csv_caminho, documentos=pasta) as client:
        busca = client.get("/rag/busca", params={"q": "anatomia e biologia", "k": 2})
        assert busca.status_code == 200
        passagens = busca.json()
        assert passagens[0]["documento"] == "Trilha de Saúde"
        assert passagens[0]["cursos"][0]["titulo"] == "Biologia Celular"

        rec = client.get(
            "/recommendations/aluno-novo",
            params={"limit": 3, "interesse": "quero programar em java"},
        )
        assert rec.status_code == 200
        corpo = rec.json()
        assert corpo["estrategia"] == "RAG"
        assert corpo["itens"][0]["origem"] == "documento"
        assert corpo["itens"][0]["curso_id"] == 3

        assert client.get("/rag/busca", params={"q": "ab"}).status_code == 422


def test_consulta_livre_e_expandida_por_radical_e_lexico():
    from app.domain.rag import expandir_consulta

    assert "developer" in expandir_consulta("Desenvolvedor")  # radical "desenvolv"
    assert "data science" in expandir_consulta("quero ser cientista de dados")
    assert "cybersecurity" in expandir_consulta("segurança da informação")
    assert "leadership" in expandir_consulta("quero liderar equipes")
    # palavras vazias somem; uma consulta so de palavras vazias fica vazia
    assert expandir_consulta("quero trabalhar com") == ""
    assert "marketing" in expandir_consulta("marketing digital")


def test_so_o_documento_mais_aderente_contribui_com_cursos(tmp_path):
    docs = {
        "A.md": (
            "# A\n\n## Uso\n\nO curso Java Web e o ponto de entrada da area de Java "
            "e aparece aqui com muitos termos de java.\n"
        ),
        "B.md": "# B\n\n## Uso\n\nO curso Biologia Celular tambem cita java uma vez, mas e de saude.\n",
    }
    cursos = load_courses(escrever_csv(tmp_path / "c.csv", CATALOGO))
    rec = Recomendador(cursos, ajustar_modelo_conteudo(cursos), _trechos(docs))

    passagens = rec.recuperar_documentos(None, "java java java", k=3)
    assert passagens[0].trecho.documento == "A"
    citados = rec.recomendar({}, limit=3, interesse="java java java")
    assert citados.estrategia == ESTRATEGIA_RAG
    assert [i.curso.id for i in citados.itens if i.origem == "documento"] == [3]


def _trechos(docs):
    pasta = pathlib.Path(tempfile.mkdtemp())
    for nome, texto in docs.items():
        (pasta / nome).write_text(texto, encoding="utf-8")
    return carregar_documentos(pasta)


def test_recuperacao_fraca_nao_reordena(tmp_path, monkeypatch):
    import app.domain.recommender as modulo

    cursos = load_courses(escrever_csv(tmp_path / "c.csv", CATALOGO))
    rec = Recomendador(cursos, ajustar_modelo_conteudo(cursos), _trechos(DOCUMENTOS))
    consulta = "quero programar em java"
    forte = rec.recomendar({}, limit=3, interesse=consulta)
    assert forte.estrategia == ESTRATEGIA_RAG

    # limiar acima do escore do melhor trecho: a recuperacao existe, mas e fraca
    monkeypatch.setattr(modulo, "SCORE_MINIMO_CITACAO", 0.99)
    fraca = rec.recomendar({}, limit=3, interesse=consulta)

    assert rec.recuperar_documentos(None, consulta), "os trechos seguem disponiveis como contexto"
    assert fraca.estrategia != ESTRATEGIA_RAG
    assert all(i.origem != "documento" for i in fraca.itens)
