package com.example.gamificacao.grupo_7.shared;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Consulta de servicos no Consul (service discovery do core para o ML). Em vez
 * de um endereco fixo, o core pergunta ao Consul quem esta saudavel
 * (/v1/health/service/{nome}?passing=true) e usa o endereco de uma instancia.
 *
 * O resultado fica em cache por alguns segundos: a consulta de recomendacao
 * esta no caminho do usuario e nao pode pagar uma ida ao Consul a cada chamada.
 * Consul fora do ar = cache esvaziado e o chamador cai no endereco padrao.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.consul.enabled", havingValue = "true")
public class ConsulCatalog {

    static final Duration VALIDADE = Duration.ofSeconds(10);

    private final RestClient client;
    private final Map<String, Cache> cache = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public ConsulCatalog(
            @Value("${app.consul.host}") String host,
            @Value("${app.consul.port:8500}") int porta
    ){
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.client = RestClient.builder()
                .baseUrl("http://" + host + ":" + porta)
                .requestFactory(factory)
                .build();
    }

    /** Visivel para testes: injeta um RestClient ja configurado. */
    ConsulCatalog(RestClient client){
        this.client = client;
    }

    /** Endereco (http://host:porta) de uma instancia saudavel do servico, se houver. */
    public Optional<String> endereco(String servico){
        Cache emCache = this.cache.get(servico);
        if (emCache != null && !emCache.expirou()){
            return emCache.endereco();
        }
        Optional<String> achado = this.consultar(servico);
        this.cache.put(servico, new Cache(achado, System.nanoTime() + VALIDADE.toNanos()));
        return achado;
    }

    /** Renova o cache em segundo plano para a proxima chamada nao pagar a consulta. */
    @Scheduled(fixedDelayString = "${app.consul.refresh-ms:10000}", initialDelayString = "${app.consul.refresh-ms:10000}")
    void renovar(){
        this.cache.clear();
    }

    private Optional<String> consultar(String servico){
        try{
            List<Map<String, Object>> instancias = this.client.get()
                    .uri(uri -> uri.path("/v1/health/service/{servico}").queryParam("passing", "true").build(servico))
                    .retrieve()
                    .body(List.class);
            if (instancias == null || instancias.isEmpty()){
                return Optional.empty();
            }
            Map<String, Object> service = (Map<String, Object>) instancias.getFirst().get("Service");
            return Optional.of("http://" + service.get("Address") + ":" + service.get("Port"));
        } catch (Exception ex){
            log.warn("Consul indisponivel para resolver {}: {}", servico, ex.getMessage());
            return Optional.empty();
        }
    }

    private record Cache(Optional<String> endereco, long expiraEm) {
        boolean expirou(){
            return System.nanoTime() > this.expiraEm;
        }
    }
}
