package com.example.gamificacao.grupo_7;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class RequestLogFilterTest {

    private final RequestLogFilter filtro = new RequestLogFilter();

    @Test
    void caminhoDeveIncluirAQueryStringQuandoExiste(){
        var comQuery = new MockHttpServletRequest("GET", "/cursos");
        comQuery.setQueryString("pagina=0&tamanho=12");
        assertEquals("/cursos?pagina=0&tamanho=12", RequestLogFilter.caminho(comQuery));

        var semQuery = new MockHttpServletRequest("GET", "/cursos");
        assertEquals("/cursos", RequestLogFilter.caminho(semQuery));
    }

    @Test
    void deveExecutarACadeiaEManterOStatus() throws ServletException, IOException{
        var request = new MockHttpServletRequest("POST", "/alunos/1/matriculas");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
            @Override
            protected void service(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res){
                res.setStatus(201);
            }
        });

        filtro.doFilter(request, response, chain);

        assertEquals(201, response.getStatus());
        assertFalse(filtro.shouldNotFilter(request));
    }

    @Test
    void healthChecksFicamForaDoLog(){
        assertTrue(filtro.shouldNotFilter(new MockHttpServletRequest("GET", "/health")));
        assertTrue(filtro.shouldNotFilter(new MockHttpServletRequest("GET", "/actuator/health")));
        assertTrue(filtro.shouldNotFilter(new MockHttpServletRequest("GET", "/actuator/health/liveness")));
        assertFalse(filtro.shouldNotFilter(new MockHttpServletRequest("GET", "/alunos")));
        assertTrue(filtro.shouldNotFilterErrorDispatch());
    }
}
