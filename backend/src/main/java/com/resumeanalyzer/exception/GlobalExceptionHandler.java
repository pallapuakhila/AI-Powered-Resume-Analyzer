package com.resumeanalyzer.exception;

import java.io.CharConversionException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import com.resumeanalyzer.dto.ApiErrorResponse;

import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private static final HttpStatus STATUS_CONTENT_TOO_LARGE = HttpStatus.valueOf(413);

	@ExceptionHandler(InvalidResumeException.class)
	public ResponseEntity<ApiErrorResponse> handleInvalidResume(InvalidResumeException ex) {
		return buildResponse(ex.getStatus(), ex.getMessage());
	}

	@ExceptionHandler(GeminiApiException.class)
	public ResponseEntity<ApiErrorResponse> handleGeminiApiException(GeminiApiException ex) {
		return buildResponse(ex.getStatus(), ex.getMessage());
	}

	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleResourceNotFound(ResourceNotFoundException ex) {
		return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiErrorResponse> handleValidationErrors(MethodArgumentNotValidException ex) {
		String message = ex.getBindingResult().getFieldErrors().stream()
				.map(error -> {
					String detail = error.getDefaultMessage() != null ? error.getDefaultMessage() : "is invalid.";
					return error.getField() + ": " + detail;
				})
				.collect(Collectors.joining(" "));
		return buildResponse(HttpStatus.BAD_REQUEST, message.isBlank() ? "Validation failed." : message);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex) {
		Throwable cause = ex.getCause();
		if (cause instanceof MismatchedInputException mismatched) {
			String fieldPath = formatJsonPath(mismatched.getPath());
			if (!fieldPath.isEmpty()) {
				Class<?> targetType = mismatched.getTargetType();
				if (targetType != null && (Collection.class.isAssignableFrom(targetType) || targetType.isArray())) {
					return buildResponse(
							HttpStatus.BAD_REQUEST,
							"Invalid value for field '" + fieldPath + "': expected a JSON array."
					);
				}
				if (mismatched instanceof InvalidFormatException && targetType != null) {
					return buildResponse(
							HttpStatus.BAD_REQUEST,
							"Invalid value for field '" + fieldPath + "': expected type " + targetType.getSimpleName() + "."
					);
				}
				return buildResponse(
						HttpStatus.BAD_REQUEST,
						"Invalid value for field '" + fieldPath + "'."
				);
			}
		}
		if (isInvalidUtf8Cause(cause)) {
			return buildResponse(
					HttpStatus.BAD_REQUEST,
					"Request body contains invalid UTF-8 bytes. Ensure the JSON payload is encoded as UTF-8 (for example, Content-Type: application/json; charset=utf-8)."
			);
		}
		if (cause instanceof StreamReadException streamRead
				&& streamRead.getMessage() != null) {
			String lowerMsg = streamRead.getMessage().toLowerCase(Locale.ROOT);
			if (lowerMsg.contains("ctrl-char") || lowerMsg.contains("control character")) {
				return buildResponse(
						HttpStatus.BAD_REQUEST,
						"Request body contains an unescaped control character in a JSON string."
				);
			}
		}
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Request body is missing or contains invalid JSON."
		);
	}

	private boolean isInvalidUtf8Cause(Throwable cause) {
		Throwable current = cause;
		int depth = 0;
		while (current != null && depth < 5) {
			if (current instanceof CharConversionException) {
				return true;
			}
			String msg = current.getMessage();
			if (msg != null && msg.toLowerCase(Locale.ROOT).contains("invalid utf-8")) {
				return true;
			}
			current = current.getCause();
			depth++;
		}
		return false;
	}

	private String formatJsonPath(List<JacksonException.Reference> path) {
		if (path == null || path.isEmpty()) {
			return "";
		}
		StringBuilder builder = new StringBuilder();
		for (JacksonException.Reference ref : path) {
			if (ref.getPropertyName() != null && !ref.getPropertyName().isBlank()) {
				if (builder.length() > 0) {
					builder.append('.');
				}
				builder.append(ref.getPropertyName());
			} else if (ref.getIndex() >= 0) {
				builder.append('[').append(ref.getIndex()).append(']');
			}
		}
		return builder.toString();
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Invalid value for parameter '" + ex.getName() + "'."
		);
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiErrorResponse> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
		return buildResponse(
				STATUS_CONTENT_TOO_LARGE,
				"Uploaded file exceeds the maximum allowed size."
		);
	}

	@ExceptionHandler(MissingServletRequestPartException.class)
	public ResponseEntity<ApiErrorResponse> handleMissingPart(MissingServletRequestPartException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Missing required file part '" + ex.getRequestPartName() + "'."
		);
	}

	@ExceptionHandler(MultipartException.class)
	public ResponseEntity<ApiErrorResponse> handleMultipartException(MultipartException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Invalid multipart file upload request. Please upload a PDF using the 'file' form field."
		);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception ex) {
		log.error("Unexpected error while processing request", ex);
		return buildResponse(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"An unexpected error occurred while processing the request."
		);
	}

	private ResponseEntity<ApiErrorResponse> buildResponse(HttpStatus status, String message) {
		ApiErrorResponse body = new ApiErrorResponse(
				status.value(),
				status.getReasonPhrase(),
				message,
				Instant.now()
		);
		return ResponseEntity.status(status).body(body);
	}
}
