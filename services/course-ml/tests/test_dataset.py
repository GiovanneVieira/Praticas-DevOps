import pytest

from app.domain.dataset import (
    ID_INDICE,
    ID_POSICAO,
    assign_ids,
    chave_titulo,
    load_courses,
    parse_rating,
    parse_viewers,
)
from tests.conftest import escrever_csv


@pytest.mark.parametrize(
    "valor, esperado",
    [
        ("4.9stars", 4.9),
        ("4.7", 4.7),
        (" 5.0stars ", 5.0),
        ("", None),
        (None, None),
        ("stars", None),
        ("9.9stars", None),
    ],
)
def test_parse_rating(valor, esperado):
    assert parse_rating(valor) == esperado


@pytest.mark.parametrize(
    "valor, esperado", [("10,438 ", 10438), ("1,000", 1000), ("", None), (None, None), ("abc", None)]
)
def test_parse_viewers(valor, esperado):
    assert parse_viewers(valor) == esperado


def test_carrega_catalogo_e_pula_linhas_que_nao_sao_curso(tmp_path):
    caminho = escrever_csv(
        tmp_path / "c.csv", [(0, "A", "X", "x", "a", "4.0stars", "10"), (1, "B", "Y", "y", "b", "", "")]
    )
    with open(caminho, "a", newline="", encoding="utf-8") as f:
        f.write("lixo,C nao e curso,Z,z,c,,\n")
    cursos = load_courses(caminho)
    assert [c.titulo for c in cursos] == ["A", "B"]
    assert cursos[0].rating == 4.0 and cursos[0].visualizacoes == 10
    assert cursos[1].rating is None and cursos[1].visualizacoes is None
    assert cursos[0].texto_conteudo == "X x a"


def test_id_por_posicao_e_unico(tmp_path):
    caminho = escrever_csv(tmp_path / "c.csv", [(5, "A", "X", "x", "a", "", ""), (5, "B", "Y", "y", "b", "", "")])
    cursos = load_courses(caminho, ID_POSICAO)
    assert [c.id for c in cursos] == [0, 1]
    assert [c.id_indice for c in cursos] == [5, 5]


def test_id_por_indice_literal_descarta_repetidos(tmp_path):
    caminho = escrever_csv(
        tmp_path / "c.csv",
        [(5, "A", "X", "x", "a", "", ""), (5, "B", "Y", "y", "b", "", ""), (7, "C", "Z", "z", "c", "", "")],
    )
    cursos = load_courses(caminho, ID_INDICE)
    assert [(c.id, c.titulo) for c in cursos] == [(5, "A"), (7, "C")]


def test_chave_titulo_normaliza():
    assert chave_titulo("  Pandas   Avançado ") == chave_titulo("pandas avançado")


def test_dataset_real_tem_ids_unicos():
    from app.settings import DATASET_PADRAO

    cursos = load_courses(DATASET_PADRAO)
    assert len(cursos) == 8092
    assert len({c.id for c in cursos}) == 8092


def test_assign_ids_politica_desconhecida():
    with pytest.raises(ValueError):
        assign_ids([], "outra")
