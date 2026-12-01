"""Rotas protegidas: POST /internal/signals."""

from __future__ import annotations

from fastapi import APIRouter, Depends, Request, Response
from pydantic import BaseModel, Field, model_validator

from app.api.deps import exigir_chave_interna
from app.domain.signals import Sinal, TipoSinal

router = APIRouter(prefix="/internal", tags=["interno"], dependencies=[Depends(exigir_chave_interna)])


class SinalIn(BaseModel):
    aluno_id: str = Field(min_length=1)
    curso_id: int = Field(ge=0)
    tipo: TipoSinal
    avaliacao: int | None = Field(default=None, ge=1, le=5)

    @model_validator(mode="after")
    def avaliacao_exige_nota(self) -> SinalIn:
        if self.tipo == TipoSinal.AVALIACAO and self.avaliacao is None:
            raise ValueError("avaliacao e obrigatoria (1-5) quando tipo = AVALIACAO")
        return self


@router.post("/signals", status_code=204, summary="Registra um sinal de interesse")
def criar_sinal(corpo: SinalIn, request: Request) -> Response:
    """Idempotente por `(aluno, curso, tipo)`: um sinal repetido atualiza. É o mesmo efeito do consumo da fila
    `curso.sinais`; existe para chamadas diretas e testes."""
    request.app.state.db.registrar_sinal(Sinal(corpo.aluno_id.strip(), corpo.curso_id, corpo.tipo, corpo.avaliacao))
    return Response(status_code=204)
