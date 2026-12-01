package com.example.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Filtro do atalho /api/swagger: so os dois caminhos exatos, so GET. */
class SwaggerRedirectFilterTest {

	private final Filter filtro = new SwaggerRedirectFilter.RedirectFilter();

	@Test
	void atalhosComOuSemBarraRedirecionamSemSeguirACadeia() throws Exception {
		for (String caminho : List.of("/api/swagger", "/api/swagger/")) {
			var resposta = new MockHttpServletResponse();
			FilterChain cadeia = mock(FilterChain.class);

			filtro.doFilter(new MockHttpServletRequest("GET", caminho), resposta, cadeia);

			assertThat(resposta.getStatus()).isEqualTo(HttpStatus.FOUND.value());
			assertThat(resposta.getHeader(HttpHeaders.LOCATION)).isEqualTo(SwaggerRedirectFilter.DESTINO);
			verify(cadeia, never()).doFilter(any(), any());
		}
	}

	@Test
	void outrosCaminhosEMetodosSeguemNormalmente() throws Exception {
		for (var caso : List.of(new String[] { "GET", "/api/swagger-ui/index.html" },
				new String[] { "GET", "/api/swagger/config" }, new String[] { "POST", "/api/swagger" },
				new String[] { "GET", "/swagger" })) {
			var resposta = new MockHttpServletResponse();
			FilterChain cadeia = mock(FilterChain.class);

			filtro.doFilter(new MockHttpServletRequest(caso[0], caso[1]), resposta, cadeia);

			assertThat(resposta.getStatus()).isEqualTo(HttpStatus.OK.value());
			verify(cadeia).doFilter(any(), any());
		}
	}

	@Test
	void registroFicaLogoAposOFiltroDeSeguranca() {
		var registro = new SwaggerRedirectFilter().swaggerRedirectFilterRegistration();

		assertThat(registro.getOrder()).isEqualTo(SwaggerRedirectFilter.ORDEM);
	}
}
