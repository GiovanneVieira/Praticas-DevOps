package com.example.gateway.security;

import static org.springframework.security.config.Customizer.withDefaults;
import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import jakarta.servlet.DispatcherType;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(JwtSecretProperties.class)
public class SecurityConfig {

	/** Claim "roles" (["ROLE_ALUNO"] / ["ROLE_ADMIN"]) -> authorities, sem prefixo. */
	@Bean
	org.springframework.core.convert.converter.Converter<org.springframework.security.oauth2.jwt.Jwt,
			org.springframework.security.authentication.AbstractAuthenticationToken> authorities() {
		var conversor = new org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter();
		conversor.setAuthoritiesClaimName("roles");
		conversor.setAuthorityPrefix("");
		return jwt -> new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,
				conversor.convert(jwt));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtSecretProperties secret) {
		// HS256 simetrico: o gateway valida (nao emite) tokens assinados pelo core
		return NimbusJwtDecoder.withSecretKey(secret.toKeySpec()).macAlgorithm(MacAlgorithm.HS256).build();
	}

	@Bean
	SecurityFilterChain securityFilterChain(
		HttpSecurity http, SecurityErrorWriter errorWriter, JwtDecoder jwtDecoder) throws Exception {
		String unauthorizedMessage = "Sessao inexistente ou expirada. Faca login novamente.";
		BearerTokenResolver tokenResolver = new CookieTokenResolver();
		http
			// API REST stateless: sem CSRF, sem sessao, sem formulario de login
			.csrf(csrf -> csrf.disable())
			.formLogin(form -> form.disable())
			.httpBasic(basic -> basic.disable())
			.logout(logout -> logout.disable())
			.requestCache(cache -> cache.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
			.authorizeHttpRequests(auth -> auth
				// Despaches de erro/async seguem sem bloquear (o BasicErrorController e o
				// DownstreamErrorAdvice produzem o JSON)
				.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
				// Endpoints publicos (sem token)
				.requestMatchers(HttpMethod.POST, "/api/login", "/api/alunos", "/api/logout").permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				// Rota de operacao do servico de ML (descoberto no Consul): so administrador.
				.requestMatchers("/api/ml/**").hasRole("ADMIN")
				// Todo o resto exige token valido: header Bearer (bots, k6) ou cookie de
				// sessao HttpOnly (navegador). A autorizacao por papel e dono fica no core.
				.anyRequest().authenticated())
			.exceptionHandling(ex -> ex
				// 401: sem token
				.authenticationEntryPoint((request, response, authException) -> errorWriter.write(response,
						HttpStatus.UNAUTHORIZED.value(), "Nao autenticado", unauthorizedMessage))
				// 403: token valido, mas sem escopo/autorizacao suficiente
				.accessDeniedHandler((request, response, denied) -> errorWriter.write(response,
						HttpStatus.FORBIDDEN.value(), "Acesso negado", "Escopo insuficiente para este recurso.")))
			.oauth2ResourceServer(oauth2 -> oauth2
				.jwt(jwt -> jwt.jwtAuthenticationConverter(authorities()).decoder(jwtDecoder))
				.bearerTokenResolver(tokenResolver)
				// 401: token invalido/expirado
				.authenticationEntryPoint((request, response, authException) -> errorWriter.write(response,
						HttpStatus.UNAUTHORIZED.value(), "Nao autenticado", unauthorizedMessage)));
		return http.build();
	}

}
