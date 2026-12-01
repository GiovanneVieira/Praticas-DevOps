package com.example.gamificacao.grupo_7;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RNF03: um aluno so alcanca recursos sob /alunos/{alunoId}/... quando o
 * {@code alunoId} do caminho e o proprio (subject do JWT). Sem isso, basta
 * trocar o id na URL para ler matriculas, vouchers ou recomendacoes de outro
 * aluno. A autenticacao (token valido) e do filtro de seguranca; este
 * interceptor cuida da autorizacao por proprietario (RBAC: ROLE_ADMIN passa) e
 * responde 403.
 */
@Slf4j
@Component
public class AlunoOwnershipInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    static final Pattern ALUNO_NO_CAMINHO = Pattern.compile("^/alunos/([^/]+)/.*");

    @Override
    public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException{
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()){
            return true;
        }
        Matcher matcher = ALUNO_NO_CAMINHO.matcher(request.getRequestURI());
        // Caminhos como /alunos/ra/{ra} e de consulta publica autenticada, nao sao recursos de um aluno.
        if (!matcher.matches() || !matcher.group(1).matches("[0-9a-fA-F-]{36}")){
            return true;
        }
        if (matcher.group(1).equals(authentication.getName())
                || authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))){
            return true;
        }
        log.warn("Acesso negado: aluno {} tentou alcancar recursos de {}", authentication.getName(), matcher.group(1));
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"status\":403,\"erro\":\"Acesso negado\","
                + "\"mensagem\":\"Voce so pode acessar os seus proprios dados\"}");
        return false;
    }
}
