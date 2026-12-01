package com.example.gamificacao.grupo_7;

import com.example.gamificacao.grupo_7.shared.JwtIssuer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

import java.io.IOException;
import java.util.Collection;

/**
 * Seguranca do core (Desafio 2, RNF03). O core valida o mesmo JWT que o
 * gateway aceita: a borda nao e o unico ponto de verificacao, entao quem
 * alcanca a aplicacao pela rede interna ainda precisa de um token valido.
 *
 * RBAC: o claim "roles" vira ROLE_ALUNO / ROLE_ADMIN. ALUNO alcanca apenas os
 * proprios recursos (AlunoOwnershipInterceptor); ADMIN lista e consulta
 * qualquer aluno. O token vem do header Bearer ou do cookie de sessao.
 *
 * Publicos: cadastro, login, logout e health. Todo o resto exige token.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] ROTAS_PUBLICAS = {
            "/login", "/logout", "/health", "/actuator/health", "/actuator/health/**", "/error" };

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, JwtDecoder jwtDecoder, BearerTokenResolver tokenResolver) throws Exception{
        http
                .csrf(AbstractHttpConfigurer::disable)
                // /logout e tratado por LogoutController (apaga o cookie de sessao), nao pelo LogoutFilter.
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(ROTAS_PUBLICAS).permitAll()
                        .requestMatchers(HttpMethod.POST, "/alunos").permitAll()
                        // Listagem de todos os alunos: so administrador.
                        .requestMatchers(HttpMethod.GET, "/alunos").hasRole("ADMIN")
                        // Metricas do actuator: lidas pelo harness de carga na rede interna.
                        .requestMatchers("/actuator/metrics", "/actuator/metrics/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(authoritiesConverter()))
                        .bearerTokenResolver(tokenResolver))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, denied) ->
                                escreverJson(response, HttpStatus.FORBIDDEN, "Acesso negado")));
        return http.build();
    }

    /** Claim "roles" (["ROLE_ALUNO"]) -> authorities, sem transformacao. */
    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> authoritiesConverter(){
        var autoridades = new org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName("roles");
        autoridades.setAuthorityPrefix("");
        return jwt -> {
            Collection<GrantedAuthority> concedidas = autoridades.convert(jwt);
            return new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                    jwt, concedidas == null ? java.util.List.of() : concedidas);
        };
    }

    /** Decodifica/valida assinatura e expiracao com o mesmo segredo usado para emitir. */
    @Bean
    public JwtDecoder jwtDecoder(@Value("${app.jwt.secret}") String segredo){
        var decoder = NimbusJwtDecoder.withSecretKey(JwtIssuer.chaveDe(segredo))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        return token -> {
            try{
                return decoder.decode(token);
            } catch (org.springframework.security.oauth2.jwt.JwtException ex){
                var erro = new org.springframework.security.oauth2.core.OAuth2Error(
                        "token_invalido", "Token de acesso invalido ou expirado", null);
                throw new org.springframework.security.oauth2.core.OAuth2AuthenticationException(erro, ex);
            }
        };
    }

    private static void escreverJson(jakarta.servlet.http.HttpServletResponse response, HttpStatus status, String mensagem)
            throws IOException{
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(java.nio.charset.StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":" + status.value() + ",\"erro\":\"" + mensagem + "\"}");
    }

    /**
     * BCrypt para senhas: usado no cadastro (encode) e no login (matches).
     * Exposto como PasswordEncoder para as camadas dependerem da abstracao (DIP).
     */
    @Bean
    public PasswordEncoder passwordEncoder(){
        return new BCryptPasswordEncoder();
    }
}
