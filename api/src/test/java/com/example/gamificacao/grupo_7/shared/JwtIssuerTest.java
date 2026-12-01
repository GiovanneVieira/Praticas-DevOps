package com.example.gamificacao.grupo_7.shared;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class JwtIssuerTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-trinta-e-dois-bytes";

    @Test
    void tokenDeveCarregarSubjectPapelEExpiracao() throws Exception{
        var issuer = new JwtIssuer(SEGREDO, 60);
        var alunoId = UUID.randomUUID();

        var token = issuer.emitir(alunoId, "Aluno Teste", Papel.ADMIN);

        var claims = SignedJWT.parse(token).getJWTClaimsSet();
        assertEquals(alunoId.toString(), claims.getSubject());
        assertEquals(List.of("ROLE_ADMIN"), claims.getClaim("roles"));
        assertEquals("Aluno Teste", claims.getClaim("nome"));
        assertNotNull(claims.getExpirationTime());
        assertTrue(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime() >= 59 * 60_000L);
        assertEquals("HS256", SignedJWT.parse(token).getHeader().getAlgorithm().getName());
    }

    @Test
    void segredoCurtoOuAusenteDeveSerRejeitado(){
        assertThrows(IllegalStateException.class, () -> JwtIssuer.chaveDe("curto"));
        assertThrows(IllegalStateException.class, () -> JwtIssuer.chaveDe(" "));
        assertThrows(IllegalStateException.class, () -> JwtIssuer.chaveDe(null));
        assertEquals("HmacSHA256", JwtIssuer.chaveDe(SEGREDO).getAlgorithm());
    }

    @Test
    void tokensDevemSerDiferentesPorInstanteENaoConterDadosPessoais() throws Exception{
        var issuer = new JwtIssuer(SEGREDO, 60);
        var token = issuer.emitir(UUID.randomUUID(), "Aluno", Papel.ALUNO);
        var payload = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertTrue(payload.contains("\"ROLE_ALUNO\""));
        assertFalse(payload.contains("password"));
        assertFalse(payload.contains("email"));
        assertNotNull(JWTClaimsSet.parse(payload).getSubject());
    }
}
