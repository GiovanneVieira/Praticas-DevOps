package com.example.gamificacao.grupo_7;

import com.example.gamificacao.grupo_7.shared.SessaoCookie;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.stereotype.Component;

/**
 * De onde vem o token: header Authorization: Bearer (bots, k6, servicos) ou,
 * na falta dele, o cookie de sessao (navegador). A validacao em si e a mesma
 * para os dois caminhos.
 */
@Component
public class TokenResolver implements BearerTokenResolver {

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(TokenResolver.class);

    private final BearerTokenResolver header = new org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver();

    @Override
    public String resolve(HttpServletRequest request){
        try{
            String token = this.header.resolve(request);
            if (token != null){
                return token;
            }
        } catch (org.springframework.security.oauth2.core.OAuth2AuthenticationException ignorado){
            // Header malformado: segue para o cookie, que pode ter sessao valida.
            LOGGER.debug("Authorization malformado; tentando o cookie de sessao");
        }
        if (request.getCookies() == null){
            return null;
        }
        for (Cookie cookie : request.getCookies()){
            if (SessaoCookie.NOME.equals(cookie.getName()) && !cookie.getValue().isBlank()){
                return cookie.getValue();
            }
        }
        return null;
    }
}
