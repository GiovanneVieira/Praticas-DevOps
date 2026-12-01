"""RabbitMQ testado apenas com fakes: nunca exige um broker de verdade."""

import asyncio
import json
import time

import pytest

from app.domain.signals import TipoSinal
from app.domain.training import treinar
from app.infra import rabbit
from app.infra.db import Database
from app.infra.jobs import GerenciadorTreinamentos
from app.infra.model_store import EstadoModelo
from app.infra.rabbit import (
    CHAVE_STATUS,
    CHAVES_SINAIS,
    EXCHANGE_DLX,
    EXCHANGE_EVENTOS,
    EXCHANGE_ML,
    FILA_SINAIS,
    FILA_SINAIS_DLQ,
    FILA_TREINAMENTO,
    FILA_TREINAMENTO_DLQ,
    PublicadorStatus,
    RabbitService,
    criar_callback,
    criar_tratador_sinais,
    criar_tratador_treinamento,
    declarar_topologia,
)

# ---------------------------------------------------------------- fakes -----
_sleep_real = asyncio.sleep


class FakeExchange:
    def __init__(self, name, type):
        self.name, self.type = name, type
        self.publicadas = []

    async def publish(self, message, routing_key="", **kwargs):
        self.publicadas.append((routing_key, message))


class FakeQueue:
    def __init__(self, name, durable=False, arguments=None):
        self.name, self.durable, self.arguments = name, durable, arguments or {}
        self.bindings = []
        self.consumer = None

    async def bind(self, exchange, routing_key=""):
        self.bindings.append((exchange.name, routing_key))

    async def consume(self, callback):
        self.consumer = callback


class FakeChannel:
    def __init__(self):
        self.exchanges, self.queues, self.fechado = {}, {}, False

    async def declare_exchange(self, name, type, durable=False, **_):
        return self.exchanges.setdefault(name, FakeExchange(name, type))

    async def declare_queue(self, name, durable=False, arguments=None, **_):
        return self.queues.setdefault(name, FakeQueue(name, durable, arguments))

    async def get_queue(self, name):
        return self.queues[name]

    async def close(self):
        self.fechado = True


class FakeMessage:
    def __init__(self, body: bytes):
        self.body = body
        self.acked = self.rejeitada = False

    async def ack(self, **_):
        self.acked = True

    async def reject(self, requeue=False, **_):
        assert requeue is False, "rejeicao deve ir para a DLQ, nao voltar a fila"
        self.rejeitada = True


def evento(event_type, curso_id=7, avaliacao=None, **extras):
    return {
        "eventId": "11111111-1111-1111-1111-111111111111",
        "eventType": event_type,
        "timestamp": "2026-11-30T12:00:00Z",
        "payload": {"alunoId": "aluno-1", "cursoId": curso_id, "avaliacao": avaliacao, **extras},
    }


@pytest.fixture
def db(tmp_path):
    return Database(tmp_path / "t.db")


# ------------------------------------------------------------ topologia -----
def test_topologia_dlq_e_bindings():
    canal = FakeChannel()
    asyncio.run(declarar_topologia(canal))

    for fila in (FILA_SINAIS, FILA_TREINAMENTO):
        assert canal.queues[fila].arguments == {"x-dead-letter-exchange": "dlx"}
        assert canal.queues[fila].durable is True
    assert set(canal.queues[FILA_SINAIS].bindings) == {(EXCHANGE_EVENTOS, k) for k in CHAVES_SINAIS}
    assert canal.queues[FILA_TREINAMENTO].bindings == [(EXCHANGE_EVENTOS, "treinamento.solicitado")]
    assert canal.exchanges[EXCHANGE_EVENTOS].type == "topic"
    assert canal.exchanges[EXCHANGE_DLX].type == "fanout"
    assert canal.exchanges[EXCHANGE_ML].type == "topic"
    for dlq in (FILA_SINAIS_DLQ, FILA_TREINAMENTO_DLQ):
        assert canal.queues[dlq].bindings == [(EXCHANGE_DLX, "")]


# -------------------------------------------------------------- sinais -----
@pytest.mark.parametrize(
    "event_type, avaliacao, tipo",
    [
        ("matricula.criada", None, TipoSinal.MATRICULA),
        ("curso.detalhado", None, TipoSinal.DETALHE),
        ("curso.concluido", None, TipoSinal.CONCLUIDO),
        ("avaliacao.registrada", 4, TipoSinal.AVALIACAO),
        ("avaliacao.registrada", None, TipoSinal.CONCLUIDO),
    ],
)
def test_mensagem_vira_sinal(db, event_type, avaliacao, tipo):
    sinal = rabbit.sinal_de_evento(evento(event_type, avaliacao=avaliacao))
    assert (sinal.aluno_id, sinal.curso_id, sinal.tipo, sinal.avaliacao) == ("aluno-1", 7, tipo, avaliacao)
    asyncio.run(criar_tratador_sinais(db)(json.dumps(evento(event_type, avaliacao=avaliacao)).encode()))
    salvo = db.listar_sinais("aluno-1")
    assert len(salvo) == 1 and salvo[0].tipo == tipo and salvo[0].event_id == "11111111-1111-1111-1111-111111111111"


def test_mensagem_repetida_nao_duplica_sinal(db):
    tratar = criar_tratador_sinais(db)
    corpo = json.dumps(evento("matricula.criada")).encode()
    asyncio.run(tratar(corpo))
    asyncio.run(tratar(corpo))
    assert len(db.listar_sinais()) == 1


@pytest.mark.parametrize(
    "corpo",
    [
        b"nao e json",
        b"[1, 2]",
        json.dumps({"eventType": "curso.detalhado"}).encode(),
        json.dumps({"eventType": "aluno.criado", "payload": {"alunoId": "a", "cursoId": 1}}).encode(),
        json.dumps(evento("curso.detalhado", cursoId="sete")).encode(),
        json.dumps(evento("avaliacao.registrada", avaliacao=9)).encode(),
        json.dumps(evento("curso.detalhado", alunoId="")).encode(),
    ],
)
def test_mensagem_invalida_e_rejeitada_para_dlq(db, corpo):
    mensagem = FakeMessage(corpo)
    asyncio.run(criar_callback(criar_tratador_sinais(db))(mensagem))
    assert mensagem.rejeitada and not mensagem.acked
    assert db.listar_sinais() == []


def test_mensagem_valida_e_acknowledged(db):
    mensagem = FakeMessage(json.dumps(evento("matricula.criada")).encode())
    asyncio.run(criar_callback(criar_tratador_sinais(db))(mensagem))
    assert mensagem.acked and not mensagem.rejeitada
    assert len(db.listar_sinais()) == 1


# ---------------------------------------------------------- treinamento ----
def jobs_de_teste(tmp_path, db, gravados):
    estado = EstadoModelo(treinar([], baseline=True))
    jobs = GerenciadorTreinamentos(
        db, estado, None, lambda: treinar([], baseline=False), ao_mudar_status=lambda j: gravados.append(j.status)
    )
    return jobs


def test_mensagem_de_treinamento_cria_job_com_id_do_barramento(tmp_path, db):
    gravados = []
    jobs = jobs_de_teste(tmp_path, db, gravados)
    corpo = {
        "eventId": "e1",
        "eventType": "treinamento.solicitado",
        "timestamp": "2026-11-30T12:00:00Z",
        "payload": {"jobId": "job-do-java", "alunoId": "aluno-9"},
    }
    asyncio.run(criar_tratador_treinamento(jobs)(json.dumps(corpo).encode()))
    for _ in range(200):
        if db.obter_treinamento("job-do-java").status == "DONE":
            break
        time.sleep(0.01)
    jobs.fechar()
    job = db.obter_treinamento("job-do-java")
    assert job.status == "DONE" and job.aluno_id == "aluno-9"
    assert gravados == ["QUEUED", "RUNNING", "DONE"]
    assert [j.job_id for j in db.listar_treinamentos("aluno-9")] == ["job-do-java"]
    # Reenvio da mesma mensagem nao cria outro job.
    asyncio.run(criar_tratador_treinamento(jobs)(json.dumps(corpo).encode()))
    assert len(db.listar_treinamentos()) == 1


@pytest.mark.parametrize(
    "payload",
    [None, {"jobId": ""}, {"jobId": 5, "alunoId": "a"}, {"jobId": "j", "alunoId": 3}],
)
def test_treinamento_invalido_vai_para_dlq(tmp_path, db, payload):
    gravados = []
    jobs = jobs_de_teste(tmp_path, db, gravados)
    jobs.fechar()
    corpo = {"eventId": "e1", "eventType": "treinamento.solicitado", "timestamp": "t", "payload": payload}
    mensagem = FakeMessage(json.dumps(corpo).encode())
    asyncio.run(criar_callback(criar_tratador_treinamento(jobs))(mensagem))
    assert mensagem.rejeitada and db.listar_treinamentos() == []


# ------------------------------------------------------------ publicador ----
class FakeConnection:
    def __init__(self, canal):
        self.canal = canal

    async def channel(self, **kwargs):
        self.kwargs = kwargs
        return self.canal


def test_publicador_publica_status_com_confirms():
    canal = FakeChannel()
    publicador = PublicadorStatus(lambda: _async(FakeConnection(canal)))
    ok = asyncio.run(publicador.publicar("job-1", "RUNNING", "detalhe"))
    assert ok is True
    exchange = canal.exchanges[EXCHANGE_ML]
    routing_key, mensagem = exchange.publicadas[0]
    assert routing_key == CHAVE_STATUS
    corpo = json.loads(mensagem.body)
    assert (
        corpo["jobId"] == "job-1"
        and corpo["status"] == "RUNNING"
        and corpo["detalhe"] == "detalhe"
        and corpo["timestamp"]
    )
    assert mensagem.content_type == "application/json"


def test_publicador_falha_sem_derrubar(caplog):
    async def conecta():
        raise ConnectionError("broker fora")

    publicador = PublicadorStatus(conecta)
    import logging

    with caplog.at_level(logging.ERROR, logger="app.infra.rabbit"):
        assert asyncio.run(publicador.publicar("job-1", "DONE", None)) is False
    assert "Falha ao publicar" in caplog.text


def test_publicador_reabre_canal_apos_falha():
    canal = FakeChannel()
    publicador = PublicadorStatus(lambda: _async(FakeConnection(canal)))

    async def falha(*_a, **_k):
        raise TimeoutError("sem confirmacao")

    exchange = canal.exchanges.setdefault(EXCHANGE_ML, FakeExchange(EXCHANGE_ML, "topic"))
    exchange.publish = falha
    assert asyncio.run(publicador.publicar("j", "DONE", None)) is False
    assert publicador._canal is None


async def _async(valor):
    return valor


# ------------------------------------------------------------- servico ------
def test_status_publicado_em_cada_mudanca(tmp_path, db):
    published = []

    async def gravar(job_id, status, detalhe):
        published.append(status)

    estado = EstadoModelo(treinar([], baseline=True))
    jobs = GerenciadorTreinamentos(db, estado, None, lambda: treinar([], baseline=False))
    servico = RabbitService("amqp://x", db=db, jobs=jobs)
    servico.publicador.publicar = gravar

    async def cenario():
        servico._loop = asyncio.get_running_loop()
        jobs.ao_mudar_status = servico.ao_mudar_status
        jobs.criar()
        for _ in range(200):
            if db.listar_treinamentos()[0].status == "DONE":
                break
            await asyncio.sleep(0.01)
        await asyncio.sleep(0.01)

    try:
        asyncio.run(cenario())
    finally:
        jobs.fechar()
    assert published == ["QUEUED", "RUNNING", "DONE"]


def test_rabbit_desabilitado_sem_url(tmp_path, db):
    servico = RabbitService("", db=db)

    async def cenario():
        await servico.iniciar()
        assert servico._tarefas == []
        await servico.parar()

    asyncio.run(cenario())
    assert servico.ativado is False


def test_consumidor_tenta_de_novo_com_backoff_quando_broker_cai(db, monkeypatch):
    tentativas = []
    esperas = []

    async def conecta():
        tentativas.append(1)
        raise ConnectionError("broker fora")

    async def sleep_fake(segundos):
        esperas.append(segundos)
        await _sleep_real(segundos)

    monkeypatch.setattr(rabbit.asyncio, "sleep", sleep_fake)
    servico = RabbitService("amqp://x", db=db, conectar=conecta, backoff_base=0.01, backoff_max=0.05)

    async def cenario():
        tarefa = asyncio.create_task(servico._consumir(FILA_SINAIS, criar_tratador_sinais(db)))
        for _ in range(500):
            if len(tentativas) >= 4:
                break
            await _sleep_real(0.01)
        tarefa.cancel()
        with pytest.raises(asyncio.CancelledError):
            await tarefa

    asyncio.run(cenario())
    assert len(tentativas) == 4
    assert [e for e in esperas if e > 0] == [
        pytest.approx(0.01),
        pytest.approx(0.02),
        pytest.approx(0.04),
        pytest.approx(0.05),
    ]  # cresce e satura


def test_consumidor_consome_filas_e_processa_mensagem(db):
    canal = FakeChannel()

    async def conecta():
        return FakeConnection(canal)

    jobs = GerenciadorTreinamentos(
        db, EstadoModelo(treinar([], baseline=True)), None, lambda: treinar([], baseline=False)
    )
    servico = RabbitService("amqp://x", db=db, jobs=jobs, conectar=conecta)

    async def cenario():
        await servico.iniciar()
        for _ in range(500):  # deixa as tarefas declararem e consumirem
            if canal.queues.get(FILA_TREINAMENTO) and canal.queues[FILA_TREINAMENTO].consumer is not None:
                break
            await _sleep_real(0.01)
        consumer = canal.queues[FILA_SINAIS].consumer
        assert consumer is not None and canal.queues[FILA_TREINAMENTO].consumer is not None
        await consumer(FakeMessage(json.dumps(evento("curso.detalhado")).encode()))
        await servico.parar()

    asyncio.run(cenario())
    jobs.fechar()
    assert [s.tipo for s in db.listar_sinais("aluno-1")] == [TipoSinal.DETALHE]


def test_conecta_usa_url_definida(db, monkeypatch):
    recebido = {}

    async def connect_robust(url, **kwargs):
        recebido.update(url=url, kwargs=kwargs)
        raise RuntimeError("para o teste")

    monkeypatch.setattr(rabbit.aio_pika, "connect_robust", connect_robust)
    servico = RabbitService("amqp://guest:guest@rabbitmq:5672//", db=db, reconnect_interval=3)

    async def sleep_fake(_):
        raise asyncio.CancelledError

    monkeypatch.setattr(rabbit.asyncio, "sleep", sleep_fake)
    with pytest.raises(RuntimeError, match="para o teste"):
        asyncio.run(servico._abrir_conexao())
    assert recebido["url"] == "amqp://guest:guest@rabbitmq:5672//" and recebido["kwargs"]["reconnect_interval"] == 3
