package com.example.gamificacao.grupo_7;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;


import static org.junit.jupiter.api.Assertions.*;

public class AlunoOwnershipInterceptorTest {

    private static final String EU = "11111111-1111-1111-1111-111111111111";
    private static final String OUTRO = "22222222-2222-2222-2222-222222222222";

    private final AlunoOwnershipInterceptor interceptor = new AlunoOwnershipInterceptor();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void limpa(){
        SecurityContextHolder.clearContext();
    }

    private void autenticar(String alunoId, String... autoridades){
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(
                alunoId, "n/a", java.util.Arrays.stream(autoridades).map(SimpleGrantedAuthority::new).toList()));
    }

    @Test
    void alunoAcessaApenasRecursosProprios() throws Exception{
        this.autenticar(EU, "ROLE_ALUNO");

        assertTrue(this.interceptor.preHandle(requisicao("/alunos/" + EU + "/matriculas"), this.response, null));
        assertFalse(this.interceptor.preHandle(requisicao("/alunos/" + OUTRO + "/matriculas"), this.response, null));
        assertEquals(403, this.response.getStatus());
        assertTrue(this.response.getContentAsString().contains("Acesso negado"));
    }

    @Test
    void administradorAcessaRecursoDeQualquerAluno() throws Exception{
        this.autenticar("admin", "ROLE_ADMIN");

        assertTrue(this.interceptor.preHandle(requisicao("/alunos/" + OUTRO + "/matriculas"), this.response, null));
        assertEquals(200, this.response.getStatus());
    }

    @Test
    void caminhosSemAlunoOuSemAutenticacaoPassam() throws Exception{
        assertTrue(this.interceptor.preHandle(requisicao("/cursos"), this.response, null));

        this.autenticar(EU, "ROLE_ALUNO");
        assertTrue(this.interceptor.preHandle(requisicao("/ranking"), this.response, null));
        assertTrue(this.interceptor.preHandle(requisicao("/alunos"), this.response, null));
    }

    private static MockHttpServletRequest requisicao(String caminho){
        var request = new MockHttpServletRequest("GET", caminho);
        request.setRequestURI(caminho);
        return request;
    }
}
