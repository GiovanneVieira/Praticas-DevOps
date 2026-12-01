package com.example.gamificacao.grupo_7;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/** Consul falsificado com um HttpServer: registra no ciclo, renova o TTL e remove ao parar. */
public class ConsulRegistrationTest {

    private HttpServer consul;
    private final List<String> chamadas = new CopyOnWriteArrayList<>();
    private String corpoDoRegistro;

    @BeforeEach
    void sobeConsulFalso() throws IOException{
        this.consul = HttpServer.create(new InetSocketAddress(0), 0);
        this.consul.createContext("/v1/agent/", exchange -> {
            this.chamadas.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            if (exchange.getRequestURI().getPath().endsWith("/service/register")){
                this.corpoDoRegistro = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        this.consul.start();
    }

    @AfterEach
    void derruba(){
        this.consul.stop(0);
    }

    @Test
    void deveRegistrarRenovarERemover(){
        var registro = new ConsulRegistration("localhost", this.consul.getAddress().getPort(), "api", 8080);
        registro.iniciar();
        registro.renovar();
        registro.parar();

        assertTrue(this.corpoDoRegistro.contains("\"Name\":\"gamificacao\""));
        assertTrue(this.corpoDoRegistro.contains("\"Address\":\"api\""));
        assertTrue(this.corpoDoRegistro.contains("\"Port\":8080"));
        assertTrue(this.corpoDoRegistro.contains("\"TTL\":\"15s\""));
        assertEquals(3, this.chamadas.size());
        assertTrue(this.chamadas.get(0).endsWith("/service/register"));
        assertTrue(this.chamadas.get(1).contains("/check/pass/service:gamificacao-"));
        assertTrue(this.chamadas.get(2).contains("/service/deregister/gamificacao-"));
    }

    @Test
    void consulForaDoArNaoPodeDerrubarAAplicacao(){
        var registro = new ConsulRegistration("localhost", 1, "api", 8080);

        assertDoesNotThrow(registro::iniciar);
        assertDoesNotThrow(registro::parar);
    }
}
