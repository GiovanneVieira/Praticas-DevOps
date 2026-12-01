"""Jobs de treinamento assincronos (em processo) com registro de status."""

from __future__ import annotations

import asyncio
import logging
import uuid
from collections.abc import Callable
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Any

from app.domain.signals import agora_iso
from app.domain.training import Treinado
from app.infra.db import (
    STATUS_DONE,
    STATUS_FAILED,
    STATUS_QUEUED,
    STATUS_RUNNING,
    Database,
    RegistroTreinamento,
)
from app.infra.model_store import EstadoModelo, salvar_modelo

logger = logging.getLogger(__name__)


class GerenciadorTreinamentos:
    """Cria jobs QUEUED e executa em um pool de threads dedicado.

    `treinar_fn` faz o trabalho pesado; `ao_mudar_status` e chamado a cada
    mudanca (QUEUED, RUNNING, DONE/FAILED) para publicar no barramento.
    """

    def __init__(
        self,
        db: Database,
        estado: EstadoModelo,
        caminho_modelo: Path | str | None,
        treinar_fn: Callable[[], Treinado],
        ao_mudar_status: Callable[[RegistroTreinamento], None] | None = None,
        workers: int = 1,
    ) -> None:
        self.db = db
        self.estado = estado
        self.caminho_modelo = caminho_modelo  # None = sem persistencia (so em memoria)
        self.treinar_fn = treinar_fn
        self.ao_mudar_status = ao_mudar_status
        self._executor = ThreadPoolExecutor(max_workers=max(1, workers), thread_name_prefix="treinamento")

    # ---- API ----------------------------------------------------------------

    def criar(self, job_id: str | None = None, aluno_id: str | None = None) -> RegistroTreinamento:
        job_id = job_id or str(uuid.uuid4())
        if self.db.existe_treinamento(job_id):
            return self.db.obter_treinamento(job_id)  # idempotente (reenvio de mensagem)
        job = self.db.criar_treinamento(job_id, aluno_id)
        self._notificar(job)
        self._executor.submit(self._executar, job_id)
        return job

    def obter(self, job_id: str) -> RegistroTreinamento | None:
        return self.db.obter_treinamento(job_id)

    def fechar(self) -> None:
        self._executor.shutdown(wait=False, cancel_futures=True)

    # ---- execucao -----------------------------------------------------------

    def _executar(self, job_id: str) -> None:
        job = self.db.atualizar_treinamento(job_id, STATUS_RUNNING)
        if job is not None:
            self._notificar(job)
        try:
            treinado = self.treinar_fn()
            detalhe = treinado.detalhe()
            if self.caminho_modelo is not None:
                salvar_modelo(treinado, self.caminho_modelo)
        except Exception as erro:  # noqa: BLE001 - qualquer falha vira status FAILED
            logger.exception("Treinamento %s falhou", job_id)
            job = self.db.atualizar_treinamento(job_id, STATUS_FAILED, f"{type(erro).__name__}: {erro}", agora_iso())
        else:
            # So troca o modelo em memoria depois de persistir com sucesso.
            self.estado.instalar(treinado)
            job = self.db.atualizar_treinamento(job_id, STATUS_DONE, detalhe, agora_iso())
        if job is not None:
            self._notificar(job)

    def _notificar(self, job: RegistroTreinamento) -> None:
        if self.ao_mudar_status is None:
            return
        try:
            self.ao_mudar_status(job)
        except Exception:  # noqa: BLE001 - notificacao nunca derruba o job
            logger.exception("Falha ao notificar status do treinamento %s", job.job_id)


def chamar_na_thread_do_loop(loop: asyncio.AbstractEventLoop, coro_fn: Callable[[], Any]) -> None:
    """Agenda uma corrotina no loop sem bloquear a thread chamadora."""
    coro = coro_fn()
    try:
        rodando = asyncio.get_running_loop()
    except RuntimeError:
        rodando = None
    if rodando is loop:
        loop.create_task(coro)
    else:
        asyncio.run_coroutine_threadsafe(coro, loop)


__all__ = [
    "GerenciadorTreinamentos",
    "STATUS_DONE",
    "STATUS_FAILED",
    "STATUS_QUEUED",
    "STATUS_RUNNING",
    "chamar_na_thread_do_loop",
]
