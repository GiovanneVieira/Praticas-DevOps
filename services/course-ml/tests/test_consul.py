"""Registro no Consul: corpo do registro, ciclos de renovacao e tolerancia a falha."""

from __future__ import annotations

import asyncio

import httpx
import pytest

from app.infra import consul


@pytest.fixture
def servico():
    s = consul.ConsulSettings(host="consul", port=8500, address="course-ml", service_port=8000)
    return consul.RegistroConsul(s)


def test_sem_consul_host_o_registro_fica_desabilitado():
    assert consul.settings_de_ambiente({}) is None
    assert consul.settings_de_ambiente({"CONSUL_HOST": "  "}) is None


def test_ambiente_configura_endereco_e_porta():
    s = consul.settings_de_ambiente(
        {"CONSUL_HOST": "consul", "CONSUL_PORT": "8501", "CONSUL_ADDRESS": "course-ml", "ML_PORT": "9000"}
    )
    assert (s.host, s.port, s.address, s.service_port) == ("consul", 8501, "course-ml", 9000)


def test_corpo_do_registro_traz_nome_endereco_e_check_ttl():
    s = consul.ConsulSettings(host="consul", port=8500, address="course-ml", service_port=8000)
    corpo = consul.corpo_do_registro("course-ml-abc", s)

    assert corpo["ID"] == "course-ml-abc"
    assert corpo["Name"] == "course-ml"
    assert (corpo["Address"], corpo["Port"]) == ("course-ml", 8000)
    assert corpo["Check"]["TTL"] == "15s"


def test_registrar_renovar_e_remover_usam_a_api_do_consul(servico):
    chamadas: list[tuple[str, str]] = []

    async def handler(request: httpx.Request) -> httpx.Response:
        chamadas.append((request.method, request.url.path))
        return httpx.Response(200)

    servico._client = httpx.AsyncClient(base_url="http://consul:8500", transport=httpx.MockTransport(handler))

    assert asyncio.run(servico.registrar()) is True
    assert asyncio.run(servico.renovar()) is True
    asyncio.run(servico.remover())

    assert chamadas[0] == ("PUT", "/v1/agent/service/register")
    assert chamadas[1] == ("PUT", f"/v1/agent/check/pass/service:{servico.service_id}")
    assert chamadas[2] == ("PUT", f"/v1/agent/service/deregister/{servico.service_id}")


def test_consul_fora_do_ar_nao_derruba_o_servico(servico):
    async def handler(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("recusado", request=request)

    servico._client = httpx.AsyncClient(base_url="http://consul:8500", transport=httpx.MockTransport(handler))

    assert asyncio.run(servico.registrar()) is False
    assert servico.registrado is False
    # renovar sem registro tenta registrar de novo (idempotente), sem lancar
    assert asyncio.run(servico.renovar()) is False
    asyncio.run(servico.remover())


def test_consul_que_cai_no_heartbeat_marca_para_reregistrar(servico):
    estado = {"up": True}

    async def handler(request: httpx.Request) -> httpx.Response:
        if not estado["up"]:
            return httpx.Response(500)
        return httpx.Response(200)

    servico._client = httpx.AsyncClient(base_url="http://consul:8500", transport=httpx.MockTransport(handler))
    assert asyncio.run(servico.registrar()) is True

    estado["up"] = False
    assert asyncio.run(servico.renovar()) is False
    assert servico.registrado is False

    estado["up"] = True
    assert asyncio.run(servico.renovar()) is True
    assert servico.registrado is True
    asyncio.run(servico.remover())
