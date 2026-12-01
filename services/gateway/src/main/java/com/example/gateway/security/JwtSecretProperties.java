package com.example.gateway.security;

import java.nio.charset.StandardCharsets;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Segredo simetrico (HS256) usado para validar os JWTs emitidos pelo core.
 * O mesmo valor precisa estar configurado no core (api/) e no gateway.
 */
@ConfigurationProperties(prefix = "gateway.security")
public class JwtSecretProperties implements InitializingBean {

	static final int MIN_SECRET_BYTES = 32;

	private String jwtSecret = "";

	public String getJwtSecret() {
		return this.jwtSecret;
	}

	public void setJwtSecret(String jwtSecret) {
		this.jwtSecret = jwtSecret;
	}

	/**
	 * Falha rapido se o segredo estiver ausente ou for curto demais para HS256.
	 */
	@Override
	public void afterPropertiesSet() {
		if (this.jwtSecret == null || this.jwtSecret.isBlank()) {
			throw new IllegalStateException(
					"Variavel de ambiente JWT_SECRET nao definida. Configure JWT_SECRET com o MESMO segredo "
							+ "usado pelo core (api/), com pelo menos 32 bytes. Ex.: JWT_SECRET=$(openssl rand -base64 48)");
		}
		int length = this.jwtSecret.getBytes(StandardCharsets.UTF_8).length;
		if (length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(String.format(
					"JWT_SECRET muito curta para HS256: %d bytes (minimo %d). "
							+ "Use o MESMO segredo, com pelo menos 32 bytes, no gateway e no core (api/).",
					length, MIN_SECRET_BYTES));
		}
	}

	public SecretKeySpec toKeySpec() {
		return new SecretKeySpec(this.jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

}
