"""Leitura do catalogo (Online_Courses.csv) e politica de ids.

O CSV e lido com pandas (dtypes como texto, sem interpretacao automatica de
NA); a limpeza de cada campo (rating, viewers) fica em funcoes puras testaveis.
"""

from __future__ import annotations

import re
from collections.abc import Iterable, Iterator
from dataclasses import dataclass
from pathlib import Path

COLUNA_INDICE = ""
COLUNAS_LIDAS = (
    COLUNA_INDICE,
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
)

# Politica de formacao do id do curso.
#   POSICAO: id = posicao da linha entre as linhas validas (0..N-1). Unico por construcao.
#   INDICE:  id = valor literal da coluna de indice; quando o valor se repete no
#            arquivo, a primeira ocorrencia prevalece e as demais sao descartadas.
ID_POSICAO = "posicao"
ID_INDICE = "indice"
ID_POLICIES = (ID_POSICAO, ID_INDICE)

_RATING = re.compile(r"^\s*(\d+(?:\.\d+)?)")


class ErroDeLeitura(ValueError):
    """CSV sem as colunas esperadas."""


@dataclass(frozen=True)
class Course:
    id: int
    titulo: str
    categoria: str
    sub_categoria: str
    skills: str
    rating: float | None
    visualizacoes: int | None
    nivel: str
    duracao: str
    url: str
    site: str
    id_indice: int

    @property
    def texto_conteudo(self) -> str:
        """Texto usado no TF-IDF: Category + Sub-Category + Skills."""
        return " ".join(parte for parte in (self.categoria, self.sub_categoria, self.skills) if parte)


def parse_rating(valor: str | None) -> float | None:
    """'4.9stars' -> 4.9; vazio ou fora da escala 0..5 -> None."""
    achado = _RATING.match(valor or "")
    if not achado:
        return None
    numero = float(achado.group(1))
    return numero if 0.0 <= numero <= 5.0 else None


def parse_viewers(valor: str | None) -> int | None:
    """'10,438 ' -> 10438; vazio -> None."""
    digitos = re.sub(r"\D", "", valor or "")
    return int(digitos) if digitos else None


def linha_e_curso(id_indice: str) -> bool:
    """So e curso a linha cuja coluna de indice e um inteiro simples."""
    return id_indice.strip().isdigit()


def course_id_for_row(politica: str, posicao: int, id_indice: int) -> int:
    if politica == ID_POSICAO:
        return posicao
    if politica == ID_INDICE:
        return id_indice
    raise ValueError(f"politica de id desconhecida: {politica!r}")


def chave_titulo(titulo: str) -> str:
    """Chave normalizada para remover titulos duplicados."""
    return " ".join(titulo.casefold().split())


# Como o pandas ja devolve as colunas na ordem de COLUNAS_LIDAS, o mapa e posicional.
_COLUNAS_POSICIONAIS = {nome: i for i, nome in enumerate(COLUNAS_LIDAS)}


def _curso_da_linha(linha: list[str], colunas: dict[str, int]) -> Course | None:
    if len(linha) <= max(colunas.values()):
        return None

    def campo(nome: str) -> str:
        return (linha[colunas[nome]] or "").strip()

    if not linha_e_curso(campo(COLUNA_INDICE)):
        return None
    return Course(
        id=-1,  # substituido pelo chamador conforme a politica
        titulo=campo("Title"),
        categoria=campo("Category"),
        sub_categoria=campo("Sub-Category"),
        skills=campo("Skills"),
        rating=parse_rating(campo("Rating")),
        visualizacoes=parse_viewers(campo("Number of viewers")),
        nivel=campo("Level"),
        duracao=campo("Duration"),
        url=campo("URL"),
        site=campo("Site"),
        id_indice=int(campo(COLUNA_INDICE)),
    )


def _ler_csv(caminho: Path | str):
    """Abre o CSV com pandas validando o cabecalho; colunas ausentes viram ErroDeLeitura."""
    import pandas as pd

    try:
        frame = pd.read_csv(caminho, dtype=str, keep_default_na=False, na_filter=False)
    except pd.errors.EmptyDataError as erro:
        raise ErroDeLeitura("CSV vazio") from erro
    # A coluna de indice do CSV vem sem nome; o pandas a chama de "Unnamed: 0".
    if COLUNA_INDICE not in frame.columns and "Unnamed: 0" in frame.columns:
        frame = frame.rename(columns={"Unnamed: 0": COLUNA_INDICE})
    faltando = [c for c in COLUNAS_LIDAS if c not in frame.columns]
    if faltando:
        raise ErroDeLeitura(f"colunas ausentes no CSV: {faltando}")
    # So as colunas usadas, na ordem esperada, como listas de str.
    return frame.loc[:, list(COLUNAS_LIDAS)].astype(str).itertuples(index=False, name=None)


def iterar_registros(caminho: Path | str) -> Iterator[Course]:
    """Le o CSV e devolve os cursos com id=-1, pulando linhas que nao sao curso."""
    for linha in _ler_csv(caminho):
        curso = _curso_da_linha(list(linha), _COLUNAS_POSICIONAIS)
        if curso is not None:
            yield curso


def assign_ids(cursos: Iterable[Course], politica: str = ID_POSICAO) -> list[Course]:
    """Aplica a politica de ids. Na politica INDICE linhas repetidas sao descartadas."""
    saida: list[Course] = []
    vistos: set[int] = set()
    course_id_for_row(politica, 0, 0)  # valida a politica antes de qualquer trabalho
    for posicao, curso in enumerate(cursos):
        id_curso = course_id_for_row(politica, posicao, curso.id_indice)
        if id_curso in vistos:
            continue
        vistos.add(id_curso)
        saida.append(_com_id(curso, id_curso))
    return saida


def _com_id(curso: Course, id_curso: int) -> Course:
    if curso.id == id_curso:
        return curso
    return Course(**{**curso.__dict__, "id": id_curso})


def load_courses(caminho: Path | str, politica: str = ID_POSICAO) -> list[Course]:
    """Carrega o catalogo completo com ids atribuidos."""
    return assign_ids(iterar_registros(caminho), politica)
