"""Persistencia do course-ml em SQLite via SQLAlchemy Core.

Duas tabelas: `sinais` (historico de interacao por aluno, idempotente por
(aluno, curso, tipo)) e `treinamentos` (solicitacoes de treino e seu status).
O dialeto e SQLite para o servico nao depender de um banco a mais na
operacao (RNF05); trocar o URL troca o banco, sem tocar nestas consultas.
"""

from __future__ import annotations

import threading
from collections.abc import Iterator
from contextlib import contextmanager
from dataclasses import dataclass
from pathlib import Path

from sqlalchemy import (
    Column,
    Index,
    Integer,
    MetaData,
    Table,
    Text,
    UniqueConstraint,
    create_engine,
    insert,
    select,
    update,
)
from sqlalchemy.dialects.sqlite import insert as sqlite_insert
from sqlalchemy.engine import Connection, Engine
from sqlalchemy.pool import StaticPool

from app.domain.signals import Sinal, TipoSinal, agora_iso

STATUS_QUEUED = "QUEUED"
STATUS_RUNNING = "RUNNING"
STATUS_DONE = "DONE"
STATUS_FAILED = "FAILED"

METADADOS = MetaData()

SINAIS = Table(
    "sinais",
    METADADOS,
    Column("id", Integer, primary_key=True, autoincrement=True),
    Column("event_id", Text),
    Column("aluno_id", Text, nullable=False),
    Column("curso_id", Integer, nullable=False),
    Column("tipo", Text, nullable=False),
    Column("avaliacao", Integer),
    Column("criado_em", Text, nullable=False),
    UniqueConstraint("aluno_id", "curso_id", "tipo", name="uq_sinal_aluno_curso_tipo"),
)
Index("idx_sinais_aluno", SINAIS.c.aluno_id)

TREINAMENTOS = Table(
    "treinamentos",
    METADADOS,
    Column("job_id", Text, primary_key=True),
    Column("aluno_id", Text),
    Column("status", Text, nullable=False),
    Column("solicitado_em", Text, nullable=False),
    Column("concluido_em", Text),
    Column("detalhe", Text),
)


@dataclass(frozen=True)
class RegistroTreinamento:
    job_id: str
    status: str
    solicitado_em: str
    concluido_em: str | None = None
    detalhe: str | None = None
    aluno_id: str | None = None


def criar_engine(caminho: Path | str) -> Engine:
    """Engine SQLite. ':memory:' usa StaticPool para a mesma conexao servir todas as threads."""
    if str(caminho) == ":memory:":
        return create_engine(
            "sqlite://",
            connect_args={"check_same_thread": False},
            poolclass=StaticPool,
        )
    return create_engine(f"sqlite:///{caminho}", connect_args={"check_same_thread": False, "timeout": 10})


def criar_engine_url(url: str) -> Engine:
    """Engine a partir de um URL SQLAlchemy completo (outro banco sem trocar as consultas)."""
    return create_engine(url, pool_pre_ping=True)


class Database:
    """Interface de persistencia do servico: sinais e treinamentos.

    Cada metodo abre (ou reusa) uma conexao e confirma sua propria transacao; os
    chamadores nao veem SQLAlchemy. Para ':memory:' as escritas sao serializadas
    por um lock (uma unica conexao compartilhada).
    """

    def __init__(self, caminho: Path | str, engine: Engine | None = None) -> None:
        caminho = Path(caminho) if not engine or str(caminho) != ":memory:" else caminho
        if engine is None:
            caminho = Path(caminho)
            if str(caminho) != ":memory:":
                caminho.parent.mkdir(parents=True, exist_ok=True)
        self.caminho = str(caminho)
        self.engine = engine or criar_engine(caminho)
        self._lock = threading.Lock()
        self._sqlite = self.engine.dialect.name == "sqlite"
        self._memoria = self._sqlite and (self.engine.url.database in (None, "") or str(caminho) == ":memory:")
        with self._conexao() as con:
            METADADOS.create_all(con)
            if self._sqlite and not self._memoria:
                con.exec_driver_sql("PRAGMA journal_mode=WAL")

    @contextmanager
    def _conexao(self) -> Iterator[Connection]:
        if self._memoria:
            with self._lock, self.engine.begin() as con:
                yield con
            return
        with self.engine.begin() as con:
            yield con

    # ---- sinais -------------------------------------------------------------

    def registrar_sinal(self, sinal: Sinal) -> None:
        """Insert idempotente: mesmo (aluno, curso, tipo) atualiza em vez de duplicar."""
        valores = {
            "event_id": sinal.event_id,
            "aluno_id": sinal.aluno_id,
            "curso_id": sinal.curso_id,
            "tipo": sinal.tipo.value,
            "avaliacao": sinal.avaliacao,
            "criado_em": sinal.criado_em or agora_iso(),
        }
        with self._conexao() as con:
            upsert = (
                sqlite_insert(SINAIS)
                .values(**valores)
                .on_conflict_do_update(
                    index_elements=["aluno_id", "curso_id", "tipo"],
                    set_={
                        "avaliacao": valores["avaliacao"],
                        "event_id": valores["event_id"] or SINAIS.c.event_id,
                    },
                )
            )
            if self._sqlite:
                con.execute(upsert)
                return
            # Outros dialetos: upsert portatil (select -> insert ou update).
            chave = select(SINAIS.c.id).where(
                SINAIS.c.aluno_id == sinal.aluno_id,
                SINAIS.c.curso_id == sinal.curso_id,
                SINAIS.c.tipo == sinal.tipo.value,
            )
            existente = con.execute(chave).first()
            if existente is None:
                con.execute(insert(SINAIS).values(**valores))
            else:
                con.execute(
                    update(SINAIS)
                    .where(SINAIS.c.id == existente[0])
                    .values(avaliacao=valores["avaliacao"], event_id=valores["event_id"] or SINAIS.c.event_id)
                )

    def listar_sinais(self, aluno_id: str | None = None) -> list[Sinal]:
        consulta = select(SINAIS).order_by(SINAIS.c.id)
        if aluno_id is not None:
            consulta = consulta.where(SINAIS.c.aluno_id == aluno_id)
        with self._conexao() as con:
            linhas = con.execute(consulta).mappings().all()
        return [
            Sinal(
                aluno_id=linha["aluno_id"],
                curso_id=int(linha["curso_id"]),
                tipo=TipoSinal(linha["tipo"]),
                avaliacao=linha["avaliacao"],
                event_id=linha["event_id"],
                criado_em=linha["criado_em"],
            )
            for linha in linhas
        ]

    # ---- treinamentos -------------------------------------------------------

    def criar_treinamento(
        self, job_id: str, aluno_id: str | None, solicitado_em: str | None = None
    ) -> RegistroTreinamento:
        registro = RegistroTreinamento(job_id, STATUS_QUEUED, solicitado_em or agora_iso(), None, None, aluno_id)
        with self._conexao() as con:
            con.execute(
                insert(TREINAMENTOS).values(
                    job_id=registro.job_id,
                    aluno_id=aluno_id,
                    status=STATUS_QUEUED,
                    solicitado_em=registro.solicitado_em,
                )
            )
        return registro

    def existe_treinamento(self, job_id: str) -> bool:
        with self._conexao() as con:
            return con.execute(select(TREINAMENTOS.c.job_id).where(TREINAMENTOS.c.job_id == job_id)).first() is not None

    def atualizar_treinamento(
        self,
        job_id: str,
        status: str,
        detalhe: str | None = None,
        concluido_em: str | None = None,
    ) -> RegistroTreinamento | None:
        with self._conexao() as con:
            linha = con.execute(select(TREINAMENTOS).where(TREINAMENTOS.c.job_id == job_id)).mappings().first()
            if linha is None:
                return None
            concluido = concluido_em if concluido_em is not None else linha["concluido_em"]
            con.execute(
                update(TREINAMENTOS)
                .where(TREINAMENTOS.c.job_id == job_id)
                .values(
                    status=status,
                    detalhe=detalhe if detalhe is not None else linha["detalhe"],
                    concluido_em=concluido,
                )
            )
        return RegistroTreinamento(
            job_id, status, linha["solicitado_em"], concluido, detalhe or linha["detalhe"], linha["aluno_id"]
        )

    def obter_treinamento(self, job_id: str) -> RegistroTreinamento | None:
        with self._conexao() as con:
            linha = con.execute(select(TREINAMENTOS).where(TREINAMENTOS.c.job_id == job_id)).mappings().first()
        return _registro(linha) if linha is not None else None

    def listar_treinamentos(self, aluno_id: str | None = None, limite: int = 100) -> list[RegistroTreinamento]:
        consulta = (
            select(TREINAMENTOS).order_by(TREINAMENTOS.c.solicitado_em.desc(), TREINAMENTOS.c.job_id).limit(limite)
        )
        if aluno_id is not None:
            consulta = consulta.where(TREINAMENTOS.c.aluno_id == aluno_id)
        with self._conexao() as con:
            linhas = con.execute(consulta).mappings().all()
        return [_registro(linha) for linha in linhas]


def _registro(linha) -> RegistroTreinamento:
    return RegistroTreinamento(
        job_id=linha["job_id"],
        status=linha["status"],
        solicitado_em=linha["solicitado_em"],
        concluido_em=linha["concluido_em"],
        detalhe=linha["detalhe"],
        aluno_id=linha["aluno_id"],
    )
