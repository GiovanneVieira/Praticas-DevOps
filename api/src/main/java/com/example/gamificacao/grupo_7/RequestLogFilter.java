package com.example.gamificacao.grupo_7;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Log de cada requisicao HTTP: metodo, caminho (com query string), status e
 * duracao. Fica na frente da cadeia de seguranca, entao registra tambem as
 * respostas 401/403 que o gateway de seguranca gera antes de qualquer
 * controller. Health checks ficam fora para nao poluir o log.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogFilter extends OncePerRequestFilter {

    static final String FORMATO = "{} {} -> {} ({} ms)";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException{
        long inicio = System.nanoTime();
        try{
            chain.doFilter(request, response);
        } finally{
            long duracaoMs = (System.nanoTime() - inicio) / 1_000_000;
            log.info(FORMATO, request.getMethod(), caminho(request), response.getStatus(), duracaoMs);
        }
    }

    /** Caminho da requisicao mais a query string, quando houver. */
    static String caminho(HttpServletRequest request){
        String query = request.getQueryString();
        return query == null || query.isBlank() ? request.getRequestURI() : request.getRequestURI() + "?" + query;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request){
        String uri = request.getRequestURI();
        return uri.endsWith("/health") || uri.startsWith("/actuator/health");
    }

    /** O despacho de erro (forward para /error) e parte da mesma requisicao: nao loga duas vezes. */
    @Override
    protected boolean shouldNotFilterErrorDispatch(){
        return true;
    }
}
