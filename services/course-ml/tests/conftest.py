"""Fixtures compartilhadas: catalogo minimo em CSV e aplicacao pronta para TestClient."""

from __future__ import annotations

import csv
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.settings import Settings

CABECALHO = [
    "",
    "Title",
    "URL",
    "Category",
    "Sub-Category",
    "Skills",
    "Rating",
    "Number of viewers",
    "Duration",
    "Site",
    "Level",
]

# Vocabularios bem distintos por area, para o teste do caminho com historico.
CATALOGO = [
    # id_indice, titulo, categoria, sub, skills, rating, viewers
    (0, "Python para Iniciantes", "Programação", "Python", "python variaveis funcoes loops", "4.5stars", "1,000 "),
    (1, "Pandas Avançado", "Programação", "Python", "python pandas dataframe series limpeza", "4.4stars", "800"),
    (2, "Java OO", "Programação", "Java", "java classes heranca interfaces polimorfismo", "4.6stars", "900"),
    (3, "Java Web", "Programação", "Java", "java spring rest api controladores", "4.3stars", "700"),
    (4, "Biologia Celular", "Saúde", "Biologia", "celula membrana organelas mitocondria", "4.8stars", "2,000 "),
    (5, "Anatomia Humana", "Saúde", "Biologia", "corpo humano ossos musculos articulacoes", "4.7stars", "1,500 "),
    (6, "Finanças Pessoais", "Negócios", "Finanças", "orcamento investimento juros dividas", "4.6stars", "3,000 "),
    (
        7,
        "Marketing Digital",
        "Negócios",
        "Marketing",
        "midias sociais anuncios campanhas conversao",
        "4.5stars",
        "2,500 ",
    ),
]


def escrever_csv(caminho: Path, linhas: list[tuple], cabecalho: list[str] | None = None) -> Path:
    with open(caminho, "w", newline="", encoding="utf-8") as destino:
        escritor = csv.writer(destino)
        escritor.writerow(cabecalho or CABECALHO)
        for linha in linhas:
            (id_indice, titulo, categoria, sub, skills, rating, viewers) = linha[:7]
            site = linha[7] if len(linha) > 7 else "Teste"
            escritor.writerow(
                [
                    id_indice,
                    titulo,
                    f"https://exemplo.test/{id_indice}",
                    categoria,
                    sub,
                    skills,
                    rating,
                    viewers,
                    "4 weeks",
                    site,
                    "",
                ]
            )
    return caminho


@pytest.fixture
def csv_caminho(tmp_path: Path) -> Path:
    return escrever_csv(tmp_path / "catalogo.csv", CATALOGO)


def criar_app(tmp_path: Path, csv_caminho: Path, documentos: Path | None = None, **extras) -> TestClient:
    # Sem pasta de documentos (padrao) o RAG fica desativado: os testes do
    # recomendador medem so conteudo/rating. tests/test_rag.py passa a pasta.
    settings = Settings(
        ml_data_dir=tmp_path / "data",
        ml_dataset_path=csv_caminho,
        ml_documents_dir=documentos if documentos is not None else tmp_path / "sem-documentos",
        ml_internal_key="chave-teste",
        rabbitmq_url="",
        **extras,
    )
    return TestClient(create_app(settings))


@pytest.fixture
def client(tmp_path: Path, csv_caminho: Path) -> TestClient:
    with criar_app(tmp_path, csv_caminho) as c:
        yield c


@pytest.fixture
def chave() -> dict[str, str]:
    return {"X-Internal-Key": "chave-teste"}
