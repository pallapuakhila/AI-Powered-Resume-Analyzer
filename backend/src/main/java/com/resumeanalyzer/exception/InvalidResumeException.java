package com.resumeanalyzer.exception;

import org.springframework.http.HttpStatus;

public class InvalidResumeException extends RuntimeException {

	private final HttpStatus status;

	public InvalidResumeException(String message) {
		this(HttpStatus.BAD_REQUEST, message);
	}

	public InvalidResumeException(HttpStatus status, String message) {
		super(message);
		this.status = status;
	}

	public InvalidResumeException(HttpStatus status, String message, Throwable cause) {
		super(message, cause);
		this.status = status;
	}

	public HttpStatus getStatus() {
		return status;
	}
}
