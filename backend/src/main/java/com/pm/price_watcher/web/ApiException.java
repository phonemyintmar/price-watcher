package com.pm.price_watcher.web;

import org.springframework.http.HttpStatus;

/**
 * Error with an HTTP status and a plain-English message. The frontend shows the message verbatim,
 * so write it for the user. Rendered as a ProblemDetail ({@code detail} = message) by {@link ApiExceptionHandler}.
 */
public class ApiException extends RuntimeException {

	private final HttpStatus status;

	public ApiException(HttpStatus status, String message) {
		super(message);
		this.status = status;
	}

	public HttpStatus getStatus() {
		return status;
	}
}
