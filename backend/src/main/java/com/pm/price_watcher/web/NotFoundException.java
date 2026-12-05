package com.pm.price_watcher.web;

import org.springframework.http.HttpStatus;

/** 404 - unknown id. */
public class NotFoundException extends ApiException {

	public NotFoundException(String message) {
		super(HttpStatus.NOT_FOUND, message);
	}
}
