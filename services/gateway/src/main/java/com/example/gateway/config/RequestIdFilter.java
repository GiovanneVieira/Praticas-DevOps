package com.example.gateway.config;

import java.util.UUID;

import org.springframework.cloud.gateway.server.mvc.filter.HttpHeadersFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * Preserva o cabecalho X-Request-Id: se o cliente ja enviou, o valor segue
 * intacto para o core; caso contrario, gera um UUID para rastrear a requisicao.
 */
@Component
public class RequestIdFilter implements HttpHeadersFilter.RequestHttpHeadersFilter, Ordered {

	public static final String HEADER = "X-Request-Id";

	@Override
	public int getOrder() {
		return Ordered.HIGHEST_PRECEDENCE;
	}

	@Override
	public HttpHeaders apply(HttpHeaders headers, ServerRequest request) {
		String requestId = headers.getFirst(HEADER);
		if (requestId != null && !requestId.isBlank()) {
			return headers;
		}
		// Os cabecalhos da requisicao sao somente leitura: copia antes de alterar
		HttpHeaders filtered = new HttpHeaders();
		filtered.putAll(headers);
		filtered.set(HEADER, UUID.randomUUID().toString());
		return filtered;
	}

}
