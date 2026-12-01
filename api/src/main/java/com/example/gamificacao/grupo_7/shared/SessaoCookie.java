package com.example.gamificacao.grupo_7.shared;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Sessao do navegador (Desafio 2). O JWT vai num cookie HttpOnly: o JavaScript
 * da aplicacao nunca enxerga o token, entao um XSS no cliente nao rouba a
 * sessao. SameSite=Lax e o envio apenas para a mesma origem (o client fala com
 * o gateway pelo caminho /api) fecham o caminho para CSRF nos navegadores
 * atuais. Bots e o harness de carga continuam usando Authorization: Bearer.
 */
@Component
public class SessaoCookie {

    public static final String NOME = "gamificacao_token";

    private final Duration validade;
    private final boolean secure;

    public SessaoCookie(
            @Value("${app.jwt.ttl-minutes:480}") long ttlMinutos,
            @Value("${app.cookie.secure:false}") boolean secure
    ){
        this.validade = Duration.ofMinutes(ttlMinutos);
        this.secure = secure;
    }

    public String criar(String token){
        return String.format("%s=%s; Path=/; Max-Age=%d; HttpOnly; SameSite=Lax%s",
                NOME, token, this.validade.toSeconds(), this.secure ? "; Secure" : "");
    }

    public String limpar(){
        return String.format("%s=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax%s",
                NOME, this.secure ? "; Secure" : "");
    }

    public static void escrever(jakarta.servlet.http.HttpServletResponse response, String cookie){
        response.addHeader(HttpHeaders.SET_COOKIE, cookie);
    }
}
