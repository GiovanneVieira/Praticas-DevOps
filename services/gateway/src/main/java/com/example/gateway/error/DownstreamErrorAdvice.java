package com.example.gateway.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import jakarta.servlet.ServletException;

/**
 * Converte falhas de comunicacao com o core (conexao recusada, timeout, sem
 * instancias no Consul etc.) em JSON amigavel em vez de devolver um stack trace.
 */
@RestControllerAdvice
public class DownstreamErrorAdvice {

	private static final Logger log = LoggerFactory.getLogger(DownstreamErrorAdvice.class);

	/**
	 * Falha de conexao/timeout com o servico downstream (core).
	 */
	@ExceptionHandler(ResourceAccessException.class)
	public ResponseEntity<ApiError> downstreamUnreachable(ResourceAccessException ex) {
		return serviceUnavailable("O servico solicitado esta fora do ar ou nao respondeu a tempo.", rootCause(ex));
	}

	/**
	 * O load balancer responde 503 sintatico quando nao ha instancias do core no
	 * Consul ("Unable to find instance for gamificacao").
	 */
	@ExceptionHandler(HttpServerErrorException.class)
	public ResponseEntity<ApiError> downstreamWithoutInstances(HttpServerErrorException ex) {
		return serviceUnavailable("Nenhuma instancia do servico solicitado esta disponivel no momento.", ex);
	}

	/**
	 * O gateway webmvc repassa falhas do downstream envoltas em ServletException.
	 * Outras ServletExceptions (ex.: 404 de recurso estatico) seguem para o
	 * tratamento padrao do Spring.
	 */
	@ExceptionHandler(ServletException.class)
	public ResponseEntity<ApiError> servletError(ServletException ex) throws ServletException {
		ResourceAccessException unreachable = find(ex, ResourceAccessException.class);
		if (unreachable != null) {
			return downstreamUnreachable(unreachable);
		}
		HttpServerErrorException noInstances = find(ex, HttpServerErrorException.class);
		if (noInstances != null) {
			return downstreamWithoutInstances(noInstances);
		}
		throw ex;
	}

	private ResponseEntity<ApiError> serviceUnavailable(String mensagem, Throwable cause) {
		log.error("Core indisponivel: {}", cause.toString());
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
			.body(new ApiError(HttpStatus.SERVICE_UNAVAILABLE.value(), "Servico indisponivel", mensagem));
	}

	private static <T extends Throwable> T find(Throwable ex, Class<T> type) {
		Throwable cause = ex;
		while (cause != null) {
			if (type.isInstance(cause)) {
				return type.cast(cause);
			}
			cause = cause.getCause() != cause ? cause.getCause() : null;
		}
		return null;
	}

	private static Throwable rootCause(Throwable ex) {
		Throwable cause = ex;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		return cause;
	}

	public record ApiError(int status, String erro, String mensagem) {
	}

}
