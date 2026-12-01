package com.example.gamificacao.grupo_7;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiServersCustomizerTest {

    private final OpenApiServersCustomizer customizer = new OpenApiServersCustomizer();

    @AfterEach
    void limpa(){
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void comPrefixoDoGatewayDevePublicarOPrefixo() {
        var request = new MockHttpServletRequest();
        request.addHeader(OpenApiServersCustomizer.CABECALHO_PREFIXO, " /api/ ");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        var api = new OpenAPI().servers(List.of(new Server().url("http://api:8080")));

        customizer.customise(api);

        assertEquals(1, api.getServers().size());
        assertEquals("/api", api.getServers().getFirst().getUrl());
        assertEquals(OpenApiServersCustomizer.DESCRICAO, api.getServers().getFirst().getDescription());
    }

    @Test
    void semPrefixoOuSemRequisicaoNaoAltera() {
        var gerada = List.of(new Server().url("http://localhost:8080"));
        var api = new OpenAPI().servers(gerada);

        customizer.customise(api);
        assertEquals(gerada, api.getServers());

        var request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        customizer.customise(api);
        assertEquals(gerada, api.getServers());
    }
}
