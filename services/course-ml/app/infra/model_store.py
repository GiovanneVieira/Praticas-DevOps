"""Artifacto do modelo (joblib) e estado corrente compartilhado pela aplicacao."""

from __future__ import annotations

import logging
import os
import threading
from pathlib import Path

import joblib

from app.domain.dataset import Course
from app.domain.training import FORMATO_DO_ARTEFATO, Treinado

logger = logging.getLogger(__name__)


def salvar_modelo(treinado: Treinado, caminho: Path | str) -> Path:
    """Grava o artifacto de forma atomica (temporario + rename)."""
    caminho = Path(caminho)
    caminho.parent.mkdir(parents=True, exist_ok=True)
    temporario = caminho.with_name(f"{caminho.name}.{os.getpid()}.tmp")
    try:
        joblib.dump(treinado, temporario)
        os.replace(temporario, caminho)
    finally:
        if temporario.exists():
            temporario.unlink()
    return caminho


def carregar_modelo(caminho: Path | str) -> Treinado | None:
    caminho = Path(caminho)
    if not caminho.exists():
        return None
    try:
        treinado = joblib.load(caminho)
    except Exception:  # artifacto corrompido/incompativel: treina de novo
        logger.exception("Artifacto %s ilegivel; sera descartado", caminho)
        return None
    if not isinstance(treinado, Treinado):
        return None
    if getattr(treinado, "formato", None) != FORMATO_DO_ARTEFATO:
        # artifacto de uma versao anterior do modelo: descarta e treina de novo
        logger.info("Artifacto %s em formato antigo; sera retreinado", caminho)
        return None
    return treinado


class EstadoModelo:
    """Modelo corrente, trocado de forma segura quando um treinamento termina."""

    def __init__(self, treinado: Treinado) -> None:
        self._lock = threading.Lock()
        self._treinado = treinado

    @property
    def treinado(self) -> Treinado:
        with self._lock:
            return self._treinado

    @property
    def cursos(self) -> list[Course]:
        return self.treinado.cursos

    def instalar(self, treinado: Treinado) -> None:
        with self._lock:
            self._treinado = treinado

    @property
    def rotulo_modelo(self) -> str:
        return "baseline" if self.treinado.baseline else "pronto"
