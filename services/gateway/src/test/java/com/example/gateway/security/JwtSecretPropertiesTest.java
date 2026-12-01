package com.example.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Falha rapido na ausencia de JWT_SECRET (requisito 4). */
class JwtSecretPropertiesTest {

	@Test
	@DisplayName("JWT_SECRET ausente -> erro claro")
	void missingSecretFailsFast() {
		JwtSecretProperties properties = new JwtSecretProperties();

		assertThatThrownBy(properties::afterPropertiesSet)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("JWT_SECRET nao definida");
	}

	@Test
	@DisplayName("JWT_SECRET em branco -> erro claro")
	void blankSecretFailsFast() {
		JwtSecretProperties properties = new JwtSecretProperties();
		properties.setJwtSecret("   ");

		assertThatThrownBy(properties::afterPropertiesSet)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("JWT_SECRET nao definida");
	}

	@Test
	@DisplayName("JWT_SECRET com menos de 32 bytes -> erro claro informando o tamanho")
	void shortSecretFailsFast() {
		JwtSecretProperties properties = new JwtSecretProperties();
		properties.setJwtSecret("curta-demais");

		assertThatThrownBy(properties::afterPropertiesSet)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("muito curta")
			.hasMessageContaining("12 bytes");
	}

	@Test
	@DisplayName("JWT_SECRET com 32+ bytes e aceita e vira chave HS256")
	void validSecretIsAccepted() {
		JwtSecretProperties properties = new JwtSecretProperties();
		properties.setJwtSecret("0123456789abcdef0123456789abcdef");

		properties.afterPropertiesSet();

		assertThat(properties.toKeySpec().getAlgorithm()).isEqualTo("HmacSHA256");
		assertThat(properties.toKeySpec().getEncoded()).hasSize(32);
	}

}
