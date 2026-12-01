package com.example.gamificacao.grupo_7;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Service discovery (Desafio 2): registra esta instancia no Consul com o nome
 * logico "gamificacao" e renova um check TTL a cada 5 s. O gateway resolve
 * lb://gamificacao pelo Consul, entao subir uma segunda instancia do core e
 * so registrar - nenhuma rota a mais para configurar.
 *
 * Feito com a HTTP API do Consul (uma chamada PUT) de proposito: o core nao
 * depende do Spring Cloud, a stack da borda. Se o Consul estiver fora, o core
 * segue atendendo; o registro e tentado de novo no proximo ciclo.
 */
@Slf4j
@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.consul.enabled", havingValue = "true")
public class ConsulRegistration {

    private final RestClient client;
    private final String endereco;
    private final int porta;
    private final String serviceId;
    private volatile boolean registrado;

    public ConsulRegistration(
            @Value("${app.consul.host}") String host,
            @Value("${app.consul.port:8500}") int porta,
            @Value("${app.consul.address:}") String endereco,
            @Value("${server.port:8080}") int portaDaAplicacao
    ){
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.client = RestClient.builder()
                .baseUrl("http://" + host + ":" + porta)
                .requestFactory(factory)
                .build();
        this.endereco = endereco;
        this.porta = portaDaAplicacao;
        this.serviceId = "gamificacao-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @PostConstruct
    void iniciar(){
        this.registrar();
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 5000)
    void renovar(){
        if (this.registrado){
            try{
                this.client.put().uri("/v1/agent/check/pass/service:" + this.serviceId).retrieve().toBodilessEntity();
            } catch (Exception ex){
                log.warn("Consul indisponivel no heartbeat: {}", ex.getMessage());
            }
        } else {
            this.registrar();
        }
    }

    private void registrar(){
        try{
            this.client.put().uri("/v1/agent/service/register")
                    .body(Map.of(
                            "ID", this.serviceId,
                            "Name", "gamificacao",
                            "Address", this.endereco,
                            "Port", this.porta,
                            "Check", Map.of(
                                    "DeregisterCriticalServiceAfter", "1m",
                                    "TTL", "15s"
                            )))
                    .retrieve().toBodilessEntity();
            this.registrado = true;
            log.info("Instancia {} registrada no Consul como gamificacao ({}:{})", this.serviceId, this.endereco, this.porta);
        } catch (Exception ex){
            log.warn("Consul indisponivel, tentando de novo no proximo ciclo: {}", ex.getMessage());
        }
    }

    @PreDestroy
    void parar(){
        try{
            this.client.put().uri("/v1/agent/service/deregister/" + this.serviceId).retrieve().toBodilessEntity();
        } catch (Exception ex){
            log.warn("Falha ao remover registro do Consul: {}", ex.getMessage());
        }
    }
}
