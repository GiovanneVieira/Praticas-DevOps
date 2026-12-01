package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.Order;
import com.example.gamificacao.grupo_7.shared.ConsulCatalog;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Adapter do servico de ML (FastAPI). O endereco vem do Consul (service
 * discovery) quando ligado, com o endereco padrao (app.ml.url) como reserva.
 * Consulta e sincrona e curta (vetores
 * pre-computados do outro lado) porque o chamador esta no meio de uma
 * requisicao do usuario; por isso o timeout e apertado. Qualquer falha
 * (fora do ar, lento, resposta invalida) vira lista vazia e a RecomendacaoService
 * cai no fallback - o ML nunca derruba cadastro, matricula ou conclusao.
 */
@Slf4j
@Component
@Order(10)
public class MlFonteDeRecomendacao implements FonteDeRecomendacao {

    private static final Duration TIMEOUT = Duration.ofMillis(800);

    private final RestClient client;
    private final String chaveInterna;
    private final String urlPadrao;
    private final ObjectProvider<ConsulCatalog> consul;

    @org.springframework.beans.factory.annotation.Autowired
    public MlFonteDeRecomendacao(
            @Value("${app.ml.url}") String url,
            @Value("${app.ml.key:}") String chaveInterna,
            ObjectProvider<ConsulCatalog> consul
    ){
        this(clienteComTimeout(url), chaveInterna, url, consul);
    }

    /** Visivel para testes: injeta um RestClient configurado (stub). */
    MlFonteDeRecomendacao(RestClient client, String chaveInterna){
        this(client, chaveInterna, "http://ml", null);
    }

    MlFonteDeRecomendacao(
            RestClient client, String chaveInterna, String urlPadrao, ObjectProvider<ConsulCatalog> consul){
        this.client = client;
        this.chaveInterna = chaveInterna;
        this.urlPadrao = urlPadrao.endsWith("/") ? urlPadrao.substring(0, urlPadrao.length() - 1) : urlPadrao;
        this.consul = consul;
    }

    private static RestClient clienteComTimeout(String url){
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(TIMEOUT);
        return RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    /** Endereco do ML: instancia saudavel no Consul ou, sem ela, o endereco padrao. */
    String endereco(){
        if (this.consul != null){
            ConsulCatalog catalogo = this.consul.getIfAvailable();
            if (catalogo != null){
                return catalogo.endereco("course-ml").orElse(this.urlPadrao);
            }
        }
        return this.urlPadrao;
    }

    @Override
    public List<CursoRecomendadoDTO> recomendar(UUID alunoId, int limite, Set<Long> excluir, String interesse){
        try{
            String consulta = this.endereco() + "/recommendations/" + alunoId
                    + "?limit=" + limite
                    + "&exclude=" + (excluir == null ? "" : String.join(",",
                            excluir.stream().sorted().map(String::valueOf).toList()))
                    // RAG: texto livre do aluno (opcional) para a busca nos documentos institucionais
                    + (interesse == null || interesse.isBlank() ? ""
                            : "&interesse=" + java.net.URLEncoder.encode(interesse.trim(), java.nio.charset.StandardCharsets.UTF_8));
            var resposta = this.client.get()
                    .uri(java.net.URI.create(consulta))
                    .headers(headers -> {
                        if (!this.chaveInterna.isBlank()){
                            headers.set("X-Internal-Key", this.chaveInterna);
                        }
                    })
                    .retrieve()
                    .body(Resposta.class);
            return Optional.ofNullable(resposta).map(Resposta::itens).orElse(List.of()).stream()
                    .filter(item -> item.cursoId() != null)
                    .map(item -> new CursoRecomendadoDTO(
                            item.cursoId(), item.titulo(), item.categoria(), item.rating(), item.motivo(), item.origem()))
                    .toList();
        } catch (Exception ex){
            log.warn("Servico de ML indisponivel para recomendacao (aluno {}): {}", alunoId, ex.getMessage());
            return List.of();
        }
    }

    @Override
    public String nome(){
        return "ml";
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Resposta(String estrategia, List<Item> itens) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(
            @com.fasterxml.jackson.annotation.JsonProperty("curso_id") Long cursoId,
            String titulo,
            String categoria,
            Double rating,
            String motivo,
            String origem
    ) {}
}
