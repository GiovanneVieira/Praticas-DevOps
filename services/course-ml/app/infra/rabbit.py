"""RabbitMQ com aio-pika: topologia, consumidores resilientes e publicacao de status.

So e ativado quando RABBITMQ_URL esta definida. Toda a logica de "o que fazer
com cada mensagem" esta em funcoes puras testaveis; este modulo faz o IO.
"""

from __future__ import annotations

import asyncio
import json
import logging
from collections.abc import Awaitable, Callable
from datetime import UTC, datetime
from typing import Any

import aio_pika
from aio_pika import ExchangeType, Message
from aio_pika.abc import AbstractChannel, AbstractConnection, AbstractIncomingMessage, AbstractQueue, DeliveryMode

from app.domain.signals import sinal_de_evento
from app.infra.db import Database
from app.infra.jobs import GerenciadorTreinamentos, chamar_na_thread_do_loop

logger = logging.getLogger(__name__)

# --- topologia de entrada (eventos do curso) --------------------------------
EXCHANGE_EVENTOS = "curso.eventos"
FILA_SINAIS = "curso.sinais"
CHAVES_SINAIS = ("matricula.*", "curso.*", "avaliacao.*")

# --- topologia de treinamento ------------------------------------------------
FILA_TREINAMENTO = "ml.treinamento"
CHAVE_TREINAMENTO = "treinamento.solicitado"

# --- topologia de saida (eventos do ML) --------------------------------------
EXCHANGE_ML = "ml.eventos"
CHAVE_STATUS = "treinamento.status"

# --- dead letter --------------------------------------------------------------
EXCHANGE_DLX = "dlx"
FILA_SINAIS_DLQ = "curso.sinais.dlq"
FILA_TREINAMENTO_DLQ = "ml.treinamento.dlq"
ARG_DLX = "x-dead-letter-exchange"

Tratador = Callable[[bytes], Awaitable[None]]


def argumentos_dead_letter() -> dict[str, str]:
    """Argumentos de declaracao que levam mensagens rejeitadas ao exchange `dlx`."""
    return {ARG_DLX: EXCHANGE_DLX}


async def declarar_topologia(channel: AbstractChannel) -> None:
    """Declara exchanges, filas, bindings e DLQs. Aceita qualquer objeto com a
    mesma interface de `aio_pika.Channel` (usado com fakes nos testes)."""
    dlx = await channel.declare_exchange(EXCHANGE_DLX, ExchangeType.FANOUT, durable=True)
    eventos = await channel.declare_exchange(EXCHANGE_EVENTOS, ExchangeType.TOPIC, durable=True)
    await channel.declare_exchange(EXCHANGE_ML, ExchangeType.TOPIC, durable=True)

    args = argumentos_dead_letter()
    sinais = await channel.declare_queue(FILA_SINAIS, durable=True, arguments=args)
    for chave in CHAVES_SINAIS:
        await sinais.bind(eventos, routing_key=chave)
    treinamento = await channel.declare_queue(FILA_TREINAMENTO, durable=True, arguments=args)
    await treinamento.bind(eventos, routing_key=CHAVE_TREINAMENTO)

    # O dlx e fanout: cada DLQ recebe tudo que for rejeitado em qualquer fila.
    for nome in (FILA_SINAIS_DLQ, FILA_TREINAMENTO_DLQ):
        fila = await channel.declare_queue(nome, durable=True)
        await fila.bind(dlx, routing_key="")


def criar_callback(tratador: Tratador) -> Callable[[AbstractIncomingMessage], Awaitable[None]]:
    """Envolve o tratador no contrato do aio-pika: ack no sucesso, reject (sem
    requeue, encaminhando ao dlx) quando o processamento falha."""

    async def callback(message: AbstractIncomingMessage) -> None:
        try:
            await tratador(message.body)
        except Exception:  # noqa: BLE001 - mensagem invalida nao pode derrubar o consumidor
            logger.exception("Mensagem rejeitada (dead letter): %.500s", message.body)
            await message.reject(requeue=False)
        else:
            await message.ack()

    return callback


def decodificar_json(corpo: bytes) -> dict[str, Any]:
    evento = json.loads(corpo)
    if not isinstance(evento, dict):
        raise ValueError("payload deve ser um objeto JSON")
    return evento


def criar_tratador_sinais(db: Database) -> Tratador:
    async def tratar(corpo: bytes) -> None:
        sinal = sinal_de_evento(decodificar_json(corpo))
        db.registrar_sinal(sinal)
        logger.info("Sinal registrado: %s", sinal)

    return tratar


def criar_tratador_treinamento(jobs: GerenciadorTreinamentos) -> Tratador:
    async def tratar(corpo: bytes) -> None:
        evento = decodificar_json(corpo)
        payload = evento.get("payload")
        if evento.get("eventType") != "treinamento.solicitado" or not isinstance(payload, dict):
            raise ValueError("evento de treinamento invalido")
        job_id = payload.get("jobId")
        if not isinstance(job_id, str) or not job_id.strip():
            raise ValueError("payload.jobId ausente ou invalido")
        aluno_id = payload.get("alunoId")
        if aluno_id is not None and not isinstance(aluno_id, str):
            raise ValueError("payload.alunoId invalido")
        job = jobs.criar(job_id.strip(), aluno_id)
        logger.info("Treinamento %s: %s", job.job_id, job.status)

    return tratar


class PublicadorStatus:
    """Publica `treinamento.status` em `ml.eventos` com publisher confirms."""

    def __init__(
        self, conectar: Callable[[], Awaitable[AbstractConnection]] | None = None, timeout: float = 10.0
    ) -> None:
        self._conectar = conectar
        self._timeout = timeout
        self._canal: AbstractChannel | None = None

    async def _obter_canal(self) -> AbstractChannel:
        if self._canal is not None and not self._canal.is_closed:
            return self._canal
        if self._conectar is None:
            raise RuntimeError("RabbitMQ desabilitado")
        conexao = await self._conectar()
        # publisher_confirms=True (padrao do aio-pika): publish aguarda o ack do broker.
        self._canal = await conexao.channel(publisher_confirms=True)
        return self._canal

    async def publicar(self, job_id: str, status: str, detalhe: str | None) -> bool:
        corpo = {
            "jobId": job_id,
            "status": status,
            "detalhe": detalhe,
            "timestamp": datetime.now(UTC).isoformat(timespec="seconds"),
        }
        try:
            canal = await self._obter_canal()
            exchange = await canal.declare_exchange(EXCHANGE_ML, ExchangeType.TOPIC, durable=True)
            await exchange.publish(
                Message(
                    body=json.dumps(corpo, ensure_ascii=False).encode("utf-8"),
                    content_type="application/json",
                    delivery_mode=DeliveryMode.PERSISTENT,
                ),
                routing_key=CHAVE_STATUS,
                timeout=self._timeout,
            )
        except Exception:  # noqa: BLE001 - falha de publicacao nao interrompe o job
            logger.exception("Falha ao publicar status do treinamento %s (%s)", job_id, status)
            self._canal = None
            return False
        return True

    def publicar_da_thread(
        self, loop: asyncio.AbstractEventLoop, job_id: str, status: str, detalhe: str | None
    ) -> None:
        chamar_na_thread_do_loop(loop, lambda: self.publicar(job_id, status, detalhe))

    async def fechar(self) -> None:
        canal, self._canal = self._canal, None
        if canal is not None:
            try:
                await canal.close()
            except Exception:  # noqa: BLE001
                logger.warning("Canal de publicacao ja estava fechado", exc_info=True)


class RabbitService:
    """Consumidores com reconexao e backoff; a API segue no ar sem o broker."""

    def __init__(
        self,
        url: str,
        db: Database,
        jobs: GerenciadorTreinamentos | None = None,
        conectar: Callable[[], Awaitable[AbstractConnection]] | None = None,
        backoff_max: float = 30.0,
        reconnect_interval: float = 5.0,
        backoff_base: float = 1.0,
    ) -> None:
        self.url = url
        self.db = db
        self.jobs = jobs
        self._backoff_base = backoff_base
        self._abrir_conexao: Callable[[], Awaitable[AbstractConnection]] = conectar or (
            lambda: aio_pika.connect_robust(url, reconnect_interval=reconnect_interval)
        )
        self.publicador = PublicadorStatus(self._abrir_conexao)
        self._backoff_max = backoff_max
        self._tarefas: list[asyncio.Task] = []
        self._loop: asyncio.AbstractEventLoop | None = None

    @property
    def ativado(self) -> bool:
        return bool(self.url)

    async def iniciar(self) -> None:
        """Cria as tarefas de consumo; nao bloqueia se o broker estiver fora."""
        self._loop = asyncio.get_running_loop()
        if not self.ativado:
            logger.info("RABBITMQ_URL nao definida: RabbitMQ desabilitado")
            return
        self._tarefas = [
            asyncio.create_task(
                self._consumir(FILA_SINAIS, criar_tratador_sinais(self.db)), name=f"consumir-{FILA_SINAIS}"
            )
        ]
        if self.jobs is not None:
            self._tarefas.append(
                asyncio.create_task(
                    self._consumir(FILA_TREINAMENTO, criar_tratador_treinamento(self.jobs)),
                    name=f"consumir-{FILA_TREINAMENTO}",
                )
            )

    async def _consumir(self, fila: str, tratador: Tratador) -> None:
        tentativa = 0
        while True:
            try:
                conexao = await self._abrir_conexao()
                canal = await conexao.channel()
                try:
                    await declarar_topologia(canal)
                    fila_declarada: AbstractQueue = await canal.get_queue(fila)
                    await fila_declarada.consume(criar_callback(tratador))
                    logger.info("Consumindo fila %s", fila)
                    tentativa = 0
                    # A conexao robusta reconecta e redeclara sozinha; aqui so esperamos.
                    await asyncio.Event().wait()
                finally:
                    await canal.close()
            except asyncio.CancelledError:
                raise
            except Exception:  # noqa: BLE001 - broker fora e condicao esperada
                espera = min(self._backoff_max, self._backoff_base * 2**tentativa)
                tentativa += 1
                logger.warning("Fila %s desconectada; nova tentativa em %.0fs", fila, espera, exc_info=True)
                await asyncio.sleep(espera)

    async def parar(self) -> None:
        for tarefa in self._tarefas:
            tarefa.cancel()
        for tarefa in self._tarefas:
            try:
                await tarefa
            except (asyncio.CancelledError, Exception):  # noqa: BLE001
                pass
        self._tarefas = []
        await self.publicador.fechar()

    def ao_mudar_status(self, job) -> None:
        if not self.ativado or self._loop is None:
            return
        self.publicador.publicar_da_thread(self._loop, job.job_id, job.status, job.detalhe)


__all__ = [
    "ARG_DLX",
    "CHAVE_STATUS",
    "CHAVE_TREINAMENTO",
    "CHAVES_SINAIS",
    "EXCHANGE_DLX",
    "EXCHANGE_EVENTOS",
    "EXCHANGE_ML",
    "FILA_SINAIS",
    "FILA_SINAIS_DLQ",
    "FILA_TREINAMENTO",
    "FILA_TREINAMENTO_DLQ",
    "PublicadorStatus",
    "RabbitService",
    "argumentos_dead_letter",
    "criar_callback",
    "criar_tratador_sinais",
    "criar_tratador_treinamento",
    "declarar_topologia",
]
