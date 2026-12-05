package com.pm.price_watcher.web;

import org.springframework.http.HttpStatus;

/** 409 - request conflicts with current state (e.g. duplicate item). */
public class ConflictException extends ApiException {

	public ConflictException(String message) {
		super(HttpStatus.CONFLICT, message);
	}
}
