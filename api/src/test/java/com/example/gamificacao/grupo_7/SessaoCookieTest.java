package com.example.gamificacao.grupo_7;

import com.example.gamificacao.grupo_7.shared.SessaoCookie;
import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;

import static org.junit.jupiter.api.Assertions.*;

public class SessaoCookieTest {

    @Test
    void cookieDeSessaoDeveSerHttpOnlySameSiteLaxECarregarOToken(){
        var cookie = new SessaoCookie(480, false).criar("abc");

        assertTrue(cookie.startsWith(SessaoCookie.NOME + "=abc;"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
        assertTrue(cookie.contains("Max-Age=" + 8 * 3600));
        assertFalse(cookie.contains("Secure"));
        assertTrue(new SessaoCookie(480, true).criar("abc").contains("Secure"));
    }

    @Test
    void limparDeveExpirarOCookie(){
        var limpo = new SessaoCookie(480, false).limpar();
        assertTrue(limpo.startsWith(SessaoCookie.NOME + "=;"));
        assertTrue(limpo.contains("Max-Age=0"));
    }

    @Test
    void resolverDevePreferirHeaderECairParaOCookie(){
        BearerTokenResolver resolver = new TokenResolver();
        var comHeader = new MockHttpServletRequest();
        comHeader.addHeader("Authorization", "Bearer do-header");
        comHeader.setCookies(new Cookie(SessaoCookie.NOME, "do-cookie"));
        assertEquals("do-header", resolver.resolve(comHeader));

        var soCookie = new MockHttpServletRequest();
        soCookie.setCookies(new Cookie("outro", "x"), new Cookie(SessaoCookie.NOME, "do-cookie"));
        assertEquals("do-cookie", resolver.resolve(soCookie));

        var semNada = new MockHttpServletRequest();
        assertNull(resolver.resolve(semNada));
    }
}
