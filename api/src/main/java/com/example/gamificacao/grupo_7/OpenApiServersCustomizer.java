package com.example.gamificacao.grupo_7;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

/**
 * Lista de "servers" do OpenAPI: a origem pela qual a API e alcancada. Acessado
 * pelo gateway (cabecalho X-Gateway-Prefix, que ele proprio envia), publica o prefixo —
 * `{ url: "/api" }` — para que o "Try it out" do Swagger UI, aberto pela borda,
 * chame http://<gateway>/api/...; sem o cabecalho (acesso direto ao core),
 * nada e alterado e vale a origem gerada pelo springdoc.
 *
 * Sem isso a lista vinha como http://api:8080 (host interno do core), que o
 * navegador nao alcanca.
 */
@Component
public class OpenApiServersCustomizer implements OpenApiCustomizer {

    static final String CABECALHO_PREFIXO = "X-Gateway-Prefix";
    static final String DESCRICAO = "Pelo API Gateway";

    @Override
    public void customise(OpenAPI openApi){
        prefixoDaRequisicao().ifPresent(prefixo -> openApi.servers(List.of(
                new Server().url(prefixo).description(DESCRICAO))));
    }

    static java.util.Optional<String> prefixoDaRequisicao(){
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos)){
            return java.util.Optional.empty();
        }
        String prefixo = atributos.getRequest().getHeader(CABECALHO_PREFIXO);
        if (!StringUtils.hasText(prefixo)){
            return java.util.Optional.empty();
        }
        String limpo = prefixo.trim();
        return java.util.Optional.of(limpo.endsWith("/") ? limpo.substring(0, limpo.length() - 1) : limpo);
    }
}
