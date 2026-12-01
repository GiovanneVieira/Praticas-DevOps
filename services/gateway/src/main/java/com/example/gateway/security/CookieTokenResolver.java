package com.example.gateway.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.stereotype.Component;

/**
 * De onde o gateway le o token: o header Authorization: Bearer (bots, harness
 * de carga) ou, na falta dele, o cookie HttpOnly de sessao que o core define no
 * login. A validacao (assinatura, expiracao) e a mesma nos dois caminhos.
 */
@Component
public class CookieTokenResolver implements BearerTokenResolver {

	public static final String COOKIE_SESSAO = "gamificacao_token";

	private final BearerTokenResolver header = new DefaultBearerTokenResolver();

	@Override
	public String resolve(HttpServletRequest request) {
		try {
			String token = this.header.resolve(request);
			if (token != null) {
				return token;
			}
		} catch (OAuth2AuthenticationException ignorado) {
			// Header malformado: segue para o cookie, que pode ter sessao valida.
		}
		if (request.getCookies() == null) {
			return null;
		}
		for (Cookie cookie : request.getCookies()) {
			if (COOKIE_SESSAO.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
				return cookie.getValue();
			}
		}
		return null;
	}

}
