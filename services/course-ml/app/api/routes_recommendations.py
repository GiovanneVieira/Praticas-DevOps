"""Rotas abertas: /health e /recommendations/{aluno_id}."""

from __future__ import annotations

import math
from typing import Annotated

from fastapi import APIRouter, HTTPException, Query, Request

from app.domain.rag import PassagemRecuperada
from app.domain.recommender import ItemRecomendado, Recomendador
from app.domain.signals import agrupar_pesos
from app.infra.model_store import EstadoModelo

router = APIRouter(tags=["recomendacoes"])


def _estado(request: Request) -> EstadoModelo:
    return request.app.state.estado


def parse_exclude(valor: str | None) -> set[int]:
    """'1,2,3' -> {1, 2, 3}. Vazios sao ignorados; texto que nao e inteiro -> 422."""
    if not valor or not valor.strip():
        return set()
    excluidos: set[int] = set()
    for parte in valor.split(","):
        parte = parte.strip()
        if not parte:
            continue
        try:
            excluidos.add(int(parte))
        except ValueError as erro:
            raise HTTPException(status_code=422, detail=f"exclude invalido: {parte!r}") from erro
    return excluidos


def numero(valor: float | None, casas: int = 2) -> float | None:
    """Formata com seguranca: NaN/infinito -> null."""
    if valor is None or not math.isfinite(valor):
        return None
    return round(float(valor), casas)


def item_dict(item: ItemRecomendado) -> dict[str, object]:
    return {
        "curso_id": item.curso.id,
        "titulo": item.curso.titulo,
        "categoria": item.curso.categoria,
        "rating": numero(item.curso.rating, 1),
        "motivo": item.motivo,
        "origem": item.origem,
    }


def passagem_dict(passagem: PassagemRecuperada, recomendador: Recomendador) -> dict[str, object]:
    curso = recomendador.por_id
    return {
        "documento": passagem.trecho.documento,
        "secao": passagem.trecho.secao,
        "texto": passagem.trecho.texto,
        "score": numero(passagem.score, 3),
        "cursos": [{"curso_id": c, "titulo": curso[c].titulo} for c in passagem.cursos if c in curso],
    }


@router.get(
    "/rag/busca",
    summary="Busca nos documentos institucionais (RAG)",
    description="Recupera os trechos de `data/documentos/` mais parecidos com o texto, com os cursos do catálogo "
    "que cada trecho cita. É a etapa de recuperação usada pela recomendação.",
    tags=["RAG"],
)
def rag_busca(
    request: Request,
    q: Annotated[str, Query(min_length=3, max_length=300)],
    k: Annotated[int, Query(ge=1, le=10)] = 4,
) -> list[dict[str, object]]:
    recomendador: Recomendador = _estado(request).treinado.recomendador
    return [passagem_dict(p, recomendador) for p in recomendador.recuperar_documentos(None, q, k)]


@router.get("/health", summary="Saúde do serviço", tags=["saúde"])
def health(request: Request) -> dict[str, str]:
    """Status do serviço e do modelo: `baseline` (treinado na subida) ou `pronto` (após um treinamento)."""
    return {"status": "ok", "modelo": _estado(request).rotulo_modelo}


@router.get(
    "/recommendations/{aluno_id}",
    summary="Recomenda cursos para um aluno",
    description=(
        "Chamada síncrona feita pelo core. Sem histórico (`sinais`), devolve o ranking global por rating "
        "bayesiano (`estrategia = RATING`); com histórico, ranqueia por similaridade de conteúdo com um perfil "
        "por área de interesse, repartindo as vagas na proporção do interesse (`CONTEUDO`); se o conteúdo não "
        "preenche `limit`, completa com o rating (`MISTO`). Cursos em `exclude` (em que o aluno já se matriculou) "
        "nunca são devolvidos. "
        "**RAG**: cursos citados nos documentos institucionais relevantes para o aluno vêm primeiro "
        "(`estrategia = RAG`, `origem = documento`). `interesse` é um texto livre do aluno (ex.: área em que "
        "quer trabalhar) usado para buscar nos documentos — útil também para quem ainda sem histórico."
    ),
)
def recommendations(
    request: Request,
    aluno_id: str,
    limit: Annotated[int, Query(ge=1, le=100)] = 3,
    exclude: str | None = None,
    interesse: Annotated[str | None, Query(max_length=300)] = None,
) -> dict[str, object]:
    if not aluno_id.strip():
        raise HTTPException(status_code=422, detail="aluno_id invalido")
    estado = _estado(request)
    recomendador: Recomendador = estado.treinado.recomendador
    sinais = request.app.state.db.listar_sinais(aluno_id)
    pesos = agrupar_pesos(sinais, recomendador.por_id)
    resultado = recomendador.recomendar(pesos, limit=limit, exclude=parse_exclude(exclude), interesse=interesse)
    return {
        "estrategia": resultado.estrategia,
        "itens": [item_dict(item) for item in resultado.itens],
    }
