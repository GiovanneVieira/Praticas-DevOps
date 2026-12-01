package com.example.gamificacao.grupo_7.shared;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Consul falsificado com um HttpServer: resolve instancias saudaveis, cacheia e tolera queda. */
public class ConsulCatalogTest {

    private HttpServer consul;
    private final AtomicInteger consultas = new AtomicInteger();
    private volatile String corpo = """
            [{"Service":{"ID":"course-ml-1","Service":"course-ml","Address":"course-ml","Port":8000}}]
            """;
    private volatile int status = 200;

    @BeforeEach
    void sobeConsulFalso() throws IOException{
        this.consul = HttpServer.create(new InetSocketAddress(0), 0);
        this.consul.createContext("/v1/health/service/", exchange -> {
            this.consultas.incrementAndGet();
            byte[] bytes = this.status == 200 ? this.corpo.getBytes() : new byte[0];
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(this.status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0){
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        this.consul.start();
    }

    @AfterEach
    void derruba(){
        this.consul.stop(0);
    }

    private ConsulCatalog catalogo(){
        var factory = new JdkClientHttpRequestFactory();
        return new ConsulCatalog(RestClient.builder()
                .baseUrl("http://localhost:" + this.consul.getAddress().getPort()).requestFactory(factory).build());
    }

    @Test
    void deveResolverUmaInstanciaSaudavelECachearOResultado(){
        var catalogo = this.catalogo();

        assertEquals(java.util.Optional.of("http://course-ml:8000"), catalogo.endereco("course-ml"));
        assertEquals(java.util.Optional.of("http://course-ml:8000"), catalogo.endereco("course-ml"));

        assertEquals(1, this.consultas.get(), "a consulta fica em cache por alguns segundos");
    }

    @Test
    void semInstanciasDeveDevolverVazio(){
        this.corpo = "[]";

        assertTrue(this.catalogo().endereco("course-ml").isEmpty());
    }

    @Test
    void consulForaDoArDeveDevolverVazioSemLancarExcecao(){
        this.status = 500;

        assertTrue(this.catalogo().endereco("course-ml").isEmpty());
    }
}
