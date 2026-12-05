package com.pm.price_watcher.web;

import org.springframework.http.HttpStatus;

/** 400 - invalid input. */
public class BadRequestException extends ApiException {

	public BadRequestException(String message) {
		super(HttpStatus.BAD_REQUEST, message);
	}
}
