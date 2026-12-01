package com.example.gamificacao.grupo_7.shared;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Emissor do JWT da plataforma (Desafio 2, RNF03). O core emite o token no
 * cadastro e no login; o gateway e o proprio core o validam com o mesmo segredo
 * (HS256). O token carrega apenas o identificador do aluno e o nome: nenhum
 * dado pessoal adicional sai da aplicacao.
 *
 * O papel (RBAC) viaja no claim "roles" e vira ROLE_ALUNO/ROLE_ADMIN na
 * validacao. O segredo vem de JWT_SECRET (minimo de 32 bytes, exigido pelo HMAC-SHA256).
 * A ausencia ou o tamanho insuficiente falha o startup, nunca em producao
 * silenciosamente.
 */
@Component
public class JwtIssuer {

    private static final JWSHeader CABECALHO = new JWSHeader.Builder(JWSAlgorithm.HS256)
            .type(JOSEObjectType.JWT)
            .build();

    private final SecretKey chave;
    private final Duration validade;

    public JwtIssuer(
            @Value("${app.jwt.secret}") String segredo,
            @Value("${app.jwt.ttl-minutes:480}") long ttlMinutos
    ){
        this.chave = chaveDe(segredo);
        this.validade = Duration.ofMinutes(ttlMinutos);
    }

    public String emitir(UUID alunoId, String nome, Papel papel){
        var agora = Instant.now();
        var claims = new JWTClaimsSet.Builder()
                .issuer("gamificacao")
                .subject(alunoId.toString())
                .claim("nome", nome)
                .claim("roles", List.of("ROLE_" + papel.name()))
                .issueTime(Date.from(agora))
                .expirationTime(Date.from(agora.plus(this.validade)))
                .build();
        try{
            var token = new SignedJWT(CABECALHO, claims);
            token.sign(new MACSigner(this.chave));
            return token.serialize();
        } catch (Exception ex){
            throw new IllegalStateException("Falha ao assinar o token de acesso", ex);
        }
    }

    /**
     * Converte o segredo configurado na chave de assinatura. Rejeita segredos
     * curtos: o HMAC-SHA256 exige ao menos 32 bytes.
     */
    public static SecretKey chaveDe(String segredo){
        if (segredo == null || segredo.isBlank()){
            throw new IllegalStateException("JWT_SECRET nao configurado");
        }
        byte[] bytes = segredo.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length < 32){
            throw new IllegalStateException("JWT_SECRET precisa ter ao menos 32 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
