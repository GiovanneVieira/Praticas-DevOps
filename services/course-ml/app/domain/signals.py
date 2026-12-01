"""Sinais de interacao do aluno: tipos, pesos e conversao de eventos."""

from __future__ import annotations

from collections.abc import Iterable, Mapping
from dataclasses import dataclass
from datetime import UTC, datetime
from enum import Enum
from typing import Any


class TipoSinal(str, Enum):
    DETALHE = "DETALHE"
    MATRICULA = "MATRICULA"
    CONCLUIDO = "CONCLUIDO"
    AVALIACAO = "AVALIACAO"


PESO_SINAL: dict[TipoSinal, float] = {
    TipoSinal.DETALHE: 1.0,
    TipoSinal.MATRICULA: 2.0,
    TipoSinal.CONCLUIDO: 3.0,
    TipoSinal.AVALIACAO: 3.0,  # avaliacao pressupoe curso concluido
}

# eventType do barramento -> tipo de sinal.
TIPOS_POR_EVENTO: dict[str, TipoSinal] = {
    "matricula.criada": TipoSinal.MATRICULA,
    "curso.detalhado": TipoSinal.DETALHE,
    "curso.concluido": TipoSinal.CONCLUIDO,
    "avaliacao.registrada": TipoSinal.AVALIACAO,
}

TIPOS_COM_AVALIACAO = (TipoSinal.AVALIACAO,)


class EventoInvalido(ValueError):
    """Evento do barramento que nao pode virar sinal."""


@dataclass(frozen=True)
class Sinal:
    aluno_id: str
    curso_id: int
    tipo: TipoSinal
    avaliacao: int | None = None
    event_id: str | None = None
    criado_em: str | None = None

    @property
    def peso(self) -> float:
        return peso_sinal(self.tipo, self.avaliacao)


def agora_iso() -> str:
    return datetime.now(UTC).isoformat(timespec="seconds")


def peso_sinal(tipo: TipoSinal | str, avaliacao: int | None = None) -> float:
    """Peso base por tipo, multiplicado por (0.5 + avaliacao/5) quando ha avaliacao."""
    base = PESO_SINAL[TipoSinal(tipo)]
    if avaliacao is None:
        return base
    return base * (0.5 + avaliacao / 5)


def _requer_texto(valor: Any, campo: str) -> str:
    if not isinstance(valor, str) or not valor.strip():
        raise EventoInvalido(f"{campo} ausente ou invalido")
    return valor.strip()


def _requer_curso_id(valor: Any) -> int:
    if isinstance(valor, bool) or not isinstance(valor, int) or valor < 0:
        raise EventoInvalido("payload.cursoId deve ser um inteiro nao negativo")
    return valor


def _validar_avaliacao(valor: Any) -> int | None:
    if valor is None:
        return None
    if isinstance(valor, bool) or not isinstance(valor, int) or not 1 <= valor <= 5:
        raise EventoInvalido("payload.avaliacao deve ser null ou um inteiro de 1 a 5")
    return valor


def sinal_de_evento(evento: Mapping[str, Any]) -> Sinal:
    """Converte a mensagem do barramento em Sinal.

    `avaliacao.registrada` sem nota vale como CONCLUIDO.
    Levanta EventoInvalido quando a mensagem nao e um evento de sinal valido.
    """
    payload = evento.get("payload")
    if not isinstance(payload, Mapping):
        raise EventoInvalido("payload ausente ou invalido")
    event_type = _requer_texto(evento.get("eventType"), "eventType")
    tipo = TIPOS_POR_EVENTO.get(event_type)
    if tipo is None:
        raise EventoInvalido(f"eventType desconhecido: {event_type}")
    avaliacao = _validar_avaliacao(payload.get("avaliacao"))
    if tipo == TipoSinal.AVALIACAO and avaliacao is None:
        tipo = TipoSinal.CONCLUIDO
    event_id = evento.get("eventId")
    if event_id is not None and not isinstance(event_id, str):
        raise EventoInvalido("eventId deve ser texto")
    return Sinal(
        aluno_id=_requer_texto(payload.get("alunoId"), "payload.alunoId"),
        curso_id=_requer_curso_id(payload.get("cursoId")),
        tipo=tipo,
        avaliacao=avaliacao,
        event_id=event_id,
        criado_em=_timestamp(evento.get("timestamp")),
    )


def _timestamp(valor: Any) -> str | None:
    if isinstance(valor, str) and valor.strip():
        return valor.strip()
    return None


def agrupar_pesos(
    sinais: Iterable[Sinal | Mapping[str, Any]], ids_conhecidos: Iterable[int] | None = None
) -> dict[int, float]:
    """Soma dos pesos por curso, ignorando cursos fora do catalogo."""
    conhecidos = set(ids_conhecidos) if ids_conhecidos is not None else None
    pesos: dict[int, float] = {}
    for sinal in sinais:
        if not isinstance(sinal, Sinal):
            sinal = _sinal_de_linha(sinal)
        if conhecidos is not None and sinal.curso_id not in conhecidos:
            continue
        pesos[sinal.curso_id] = pesos.get(sinal.curso_id, 0.0) + sinal.peso
    return pesos


def _sinal_de_linha(linha: Mapping[str, Any]) -> Sinal:
    return Sinal(
        aluno_id=str(linha["aluno_id"]),
        curso_id=int(linha["curso_id"]),
        tipo=TipoSinal(linha["tipo"]),
        avaliacao=linha.get("avaliacao"),
        event_id=linha.get("event_id"),
        criado_em=linha.get("criado_em"),
    )
