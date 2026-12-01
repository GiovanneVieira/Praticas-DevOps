package com.example.gateway.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CookieTokenResolverTest {

	private final CookieTokenResolver resolver = new CookieTokenResolver();

	@Test
	void headerTemPrecedenciaSobreOCookie() {
		var request = new MockHttpServletRequest();
		request.addHeader("Authorization", "Bearer do-header");
		request.setCookies(new Cookie(CookieTokenResolver.COOKIE_SESSAO, "do-cookie"));

		assertEquals("do-header", this.resolver.resolve(request));
	}

	@Test
	void semHeaderUsaOCookieDeSessao() {
		var request = new MockHttpServletRequest();
		request.setCookies(new Cookie("outro", "x"), new Cookie(CookieTokenResolver.COOKIE_SESSAO, "do-cookie"));

		assertEquals("do-cookie", this.resolver.resolve(request));
	}

	@Test
	void headerMalformadoNaoImpedeOCookie() {
		var request = new MockHttpServletRequest();
		request.addHeader("Authorization", "Basic abc");
		request.setCookies(new Cookie(CookieTokenResolver.COOKIE_SESSAO, "do-cookie"));

		assertEquals("do-cookie", this.resolver.resolve(request));
	}

	@Test
	void semNadaRetornaNulo() {
		assertNull(this.resolver.resolve(new MockHttpServletRequest()));
	}

}
