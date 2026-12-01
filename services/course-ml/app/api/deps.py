"""Dependencias compartilhadas das rotas."""

from __future__ import annotations

import hmac

from fastapi import Header, HTTPException, Request


def exigir_chave_interna(request: Request, x_internal_key: str | None = Header(default=None)) -> None:
    """Protege /internal/* e /trainings*: exige X-Internal-Key == ML_INTERNAL_KEY.

    Sem chave configurada o acesso e negado (falha fechada).
    """
    esperada = request.app.state.settings.ml_internal_key
    if not esperada or not x_internal_key or not hmac.compare_digest(x_internal_key, esperada):
        raise HTTPException(status_code=401, detail="X-Internal-Key invalida ou ausente")
