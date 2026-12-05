package com.pm.price_watcher.web;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Collection;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns every error into a ProblemDetail JSON body whose {@code detail} is a plain-English message the
 * frontend shows verbatim. Spring MVC's own errors (404 route, 405, ...) keep the base class handling.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	/** Our own errors: status and message come from the exception. */
	@ExceptionHandler(ApiException.class)
	ProblemDetail handleApiException(ApiException ex) {
		return ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
	}

	/** Bean validation on service/component methods (@Validated). */
	@ExceptionHandler(ConstraintViolationException.class)
	ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				join(ex.getConstraintViolations().stream().map(ConstraintViolation::getMessage)));
	}

	/** Anything unexpected: log it and hide internals from the user. */
	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex) {
		log.error("Unhandled error", ex);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server.");
	}

	/** @Valid request body failed validation. */
	@Override
	protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return withDetail(ex, messages(ex.getAllErrors()), headers, status, request);
	}

	/** Constraint annotations on controller parameters (path variables, query params) failed. */
	@Override
	protected @Nullable ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return withDetail(ex, messages(ex.getAllErrors()), headers, status, request);
	}

	/** Body missing, not JSON, or a value of the wrong type (e.g. unknown enum name). */
	@Override
	protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return withDetail(ex, "The request body is missing or is not valid JSON.", headers, status, request);
	}

	/** Path variable or query param could not be converted (e.g. bad id or date). */
	@Override
	protected @Nullable ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		String name = ex.getPropertyName() != null ? ex.getPropertyName() : "parameter";
		return withDetail(ex, "Invalid value '" + ex.getValue() + "' for " + name + ".", headers, status, request);
	}

	private @Nullable ResponseEntity<Object> withDetail(Exception ex, String detail, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, detail), headers, status, request);
	}

	private static String messages(Collection<? extends MessageSourceResolvable> errors) {
		return join(errors.stream().map(MessageSourceResolvable::getDefaultMessage));
	}

	/** Distinct messages as one sentence list, e.g. "Name is required. Days must be 1 to 365." */
	private static String join(Stream<String> messages) {
		String joined = messages.filter(m -> m != null && !m.isBlank()).distinct().collect(Collectors.joining(" "));
		return joined.isEmpty() ? "The request is not valid." : joined;
	}
}
