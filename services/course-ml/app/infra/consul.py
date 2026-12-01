"""Registro desta instância no Consul (service discovery).

Feito com a HTTP API do Consul (duas chamadas PUT), sem dependência de
cliente: o serviço registra como "course-ml" com um check TTL e renova o
check em segundo plano. Se o Consul estiver fora, o serviço segue atendindo e
tenta registrar de novo no ciclo seguinte — descoberta nunca derruba o ML.
"""

from __future__ import annotations

import asyncio
import logging
import os
import socket
import uuid
from dataclasses import dataclass

import httpx

logger = logging.getLogger(__name__)

NOME_SERVICO = "course-ml"
TTL_CHECK = "15s"


@dataclass(frozen=True)
class ConsulSettings:
    host: str
    port: int
    address: str
    service_port: int
    intervalo_renovacao: float = 5.0


def settings_de_ambiente(env: dict[str, str] | None = None) -> ConsulSettings | None:
    """CONSUL_HOST vazio ou ausente desabilita o registro."""
    env = os.environ if env is None else env
    host = (env.get("CONSUL_HOST") or "").strip()
    if not host:
        return None
    return ConsulSettings(
        host=host,
        port=int(env.get("CONSUL_PORT", "8500")),
        address=env.get("CONSUL_ADDRESS") or socket.gethostname(),
        service_port=int(env.get("ML_PORT", "8000")),
        intervalo_renovacao=float(env.get("CONSUL_HEARTBEAT_SECONDS", "5")),
    )


def corpo_do_registro(service_id: str, s: ConsulSettings) -> dict:
    return {
        "ID": service_id,
        "Name": NOME_SERVICO,
        "Address": s.address,
        "Port": s.service_port,
        "Check": {"DeregisterCriticalServiceAfter": "1m", "TTL": TTL_CHECK},
    }


class RegistroConsul:
    def __init__(self, settings: ConsulSettings, client: httpx.AsyncClient | None = None) -> None:
        self.settings = settings
        self.service_id = f"{NOME_SERVICO}-{uuid.uuid4().hex[:8]}"
        self._client = client or httpx.AsyncClient(base_url=f"http://{settings.host}:{settings.port}", timeout=2.0)
        self._tarefa: asyncio.Task[None] | None = None
        self.registrado = False

    async def registrar(self) -> bool:
        try:
            r = await self._client.put(
                "/v1/agent/service/register", json=corpo_do_registro(self.service_id, self.settings)
            )
            r.raise_for_status()
        except httpx.HTTPError as erro:
            logger.warning("Consul indisponível (%s); tentando de novo no próximo ciclo", erro)
            return False
        self.registrado = True
        logger.info(
            "Instância %s registrada no Consul como %s (%s:%s)",
            self.service_id,
            NOME_SERVICO,
            self.settings.address,
            self.settings.service_port,
        )
        return True

    async def renovar(self) -> bool:
        if not self.registrado:
            return await self.registrar()
        try:
            r = await self._client.put(f"/v1/agent/check/pass/service:{self.service_id}")
            r.raise_for_status()
            return True
        except httpx.HTTPError as erro:
            logger.warning("Consul indisponível no heartbeat: %s", erro)
            self.registrado = False
            return False

    async def remover(self) -> None:
        if self._tarefa is not None:
            self._tarefa.cancel()
            self._tarefa = None
        try:
            if self.registrado:
                await self._client.put(f"/v1/agent/service/deregister/{self.service_id}")
        except httpx.HTTPError as erro:
            logger.warning("Falha ao remover registro do Consul: %s", erro)
        await self._client.aclose()

    def iniciar_em_segundo_plano(self, loop: asyncio.AbstractEventLoop) -> None:
        async def ciclo() -> None:
            while True:
                await self.renovar()
                await asyncio.sleep(self.settings.intervalo_renovacao)

        self._tarefa = loop.create_task(ciclo())
