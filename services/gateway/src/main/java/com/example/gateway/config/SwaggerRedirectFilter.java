package com.example.gateway.config;

import java.io.IOException;
import java.util.Set;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Atalho do Swagger UI pela borda: {@code /api/swagger} (com ou sem barra)
 * responde 302 para {@code /api/swagger-ui/index.html}, que segue roteado ao
 * core como qualquer outro /api/**.
 *
 * E um filtro de servlet, e nao um controller: a rota generica /api/** do
 * gateway e avaliada antes dos controllers e engoliria o caminho. Roda DEPOIS
 * da cadeia de seguranca, entao sem sessao valida a resposta continua sendo o
 * 401 padrao. O redirecionamento nativo do core (/swagger ->
 * /swagger-ui/index.html) nao serve aqui porque o resultado nao tem o prefixo
 * /api; a referencia absoluta da pagina (/docs/swagger-config) e coberta pela
 * rota "docs" do gateway.
 */
@Configuration
public class SwaggerRedirectFilter {

	public static final String DESTINO = "/api/swagger-ui/index.html";

	/**
	 * Logo apos o filtro da cadeia de seguranca do Spring Boot (registrado com
	 * ordem -100). Assim, sem sessao valida a resposta e o 401 padrao — o teste
	 * de integracao swaggerUiPelaBorda confere exatamente essa ordem.
	 */
	static final int ORDEM = -100 + 1;

	private static final Set<String> ATALHOS = Set.of("/api/swagger", "/api/swagger/");

	@Bean
	public FilterRegistrationBean<Filter> swaggerRedirectFilterRegistration() {
		var registro = new FilterRegistrationBean<Filter>(new RedirectFilter());
		registro.setOrder(ORDEM);
		return registro;
	}

	static class RedirectFilter implements Filter {

		@Override
		public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
				throws IOException, ServletException {
			if (req instanceof HttpServletRequest request && res instanceof HttpServletResponse response
					&& "GET".equalsIgnoreCase(request.getMethod()) && ATALHOS.contains(request.getRequestURI())) {
				response.setStatus(HttpStatus.FOUND.value());
				response.setHeader(HttpHeaders.LOCATION, DESTINO);
				return;
			}
			chain.doFilter(req, res);
		}

	}

}
