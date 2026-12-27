package com.resumeanalyzer.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.resumeanalyzer.exception.GeminiApiException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class GeminiClient {

	private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
	private static final int MAX_ERROR_LOG_LENGTH = 500;
	private static final Pattern KEY_QUERY_PARAM_PATTERN = Pattern.compile("(?i)(key=)[^&\\s\"']+");
	private static final Pattern CONTROL_WHITESPACE_PATTERN = Pattern.compile("[\\r\\n\\t]+");

	private final String apiKey;
	private final String model;
	private final String baseUrl;
	private final Duration timeout;
	private final ObjectMapper objectMapper;
	private final HttpClient httpClient;

	@Autowired
	public GeminiClient(
			@Value("${app.gemini.api-key:}") String apiKey,
			@Value("${app.gemini.model:gemini-3.5-flash-lite}") String model,
			@Value("${app.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
			@Value("${app.gemini.timeout-seconds:45}") long timeoutSeconds,
			ObjectMapper objectMapper) {
		this(
				apiKey,
				model,
				baseUrl,
				timeoutSeconds,
				objectMapper,
				HttpClient.newBuilder()
						.connectTimeout(Duration.ofSeconds(Math.max(5, Math.min(timeoutSeconds, 30))))
						.build()
		);
	}

	GeminiClient(
			String apiKey,
			String model,
			String baseUrl,
			long timeoutSeconds,
			ObjectMapper objectMapper,
			HttpClient httpClient) {
		this.apiKey = apiKey == null ? "" : apiKey.trim();
		this.model = model == null || model.isBlank() ? "gemini-3.5-flash-lite" : model.trim();
		this.baseUrl = normalizeBaseUrl(baseUrl);
		this.timeout = Duration.ofSeconds(Math.max(5, timeoutSeconds));
		this.objectMapper = objectMapper;
		this.httpClient = httpClient;
	}

	public String getModel() {
		return model;
	}

	public String generateJsonContent(String prompt, Map<String, Object> responseSchema) {
		if (apiKey.isBlank()) {
			throw new GeminiApiException(
					HttpStatus.SERVICE_UNAVAILABLE,
					"Gemini API key is not configured on the backend. Set the GEMINI_API_KEY environment variable."
			);
		}

		URI endpoint = URI.create(baseUrl + "/models/" + model + ":generateContent");
		String requestBody = buildRequestBody(prompt, responseSchema);

		HttpRequest httpRequest = HttpRequest.newBuilder(endpoint)
				.timeout(timeout)
				.header("Content-Type", "application/json")
				.header("x-goog-api-key", apiKey)
				.POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
				.build();

		HttpResponse<String> httpResponse;
		try {
			httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (HttpTimeoutException ex) {
			log.warn("Gemini API request timed out after {} seconds", timeout.toSeconds());
			throw new GeminiApiException(
					HttpStatus.GATEWAY_TIMEOUT,
					"Gemini AI request timed out. Please try again later.",
					ex
			);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI request was interrupted.",
					ex
			);
		} catch (IOException ex) {
			log.warn("Failed to communicate with Gemini API: {}", ex.getMessage());
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Unable to connect to the Gemini AI service. Please try again later.",
					ex
			);
		}

		int statusCode = httpResponse.statusCode();
		if (statusCode < 200 || statusCode >= 300) {
			throw mapHttpError(statusCode, httpResponse.body());
		}

		return extractTextFromGeminiResponse(httpResponse.body());
	}

	private String buildRequestBody(String prompt, Map<String, Object> responseSchema) {
		Map<String, Object> generationConfig = Map.of(
				"responseMimeType", "application/json",
				"responseSchema", responseSchema,
				"temperature", 0.2
		);

		Map<String, Object> payload = Map.of(
				"contents", List.of(
						Map.of("parts", List.of(Map.of("text", prompt)))
				),
				"generationConfig", generationConfig
		);

		try {
			return objectMapper.writeValueAsString(payload);
		} catch (JacksonException ex) {
			throw new GeminiApiException(
					HttpStatus.INTERNAL_SERVER_ERROR,
					"Failed to build the Gemini AI request payload.",
					ex
			);
		}
	}

	private GeminiApiException mapHttpError(int statusCode, String responseBody) {
		String sanitizedDetails = extractSanitizedErrorSummary(responseBody);
		if (sanitizedDetails.isEmpty()) {
			log.warn("Gemini API returned HTTP status {}", statusCode);
		} else {
			log.warn("Gemini API returned HTTP status {}: {}", statusCode, sanitizedDetails);
		}
		if (statusCode == 429) {
			return new GeminiApiException(
					HttpStatus.TOO_MANY_REQUESTS,
					"Gemini API rate limit exceeded. Please wait and try again."
			);
		}
		if (statusCode == 401 || statusCode == 403) {
			return new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini API authentication failed. Verify the backend GEMINI_API_KEY configuration."
			);
		}
		if (statusCode == 404) {
			return new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Configured Gemini model '" + model + "' was not found. Check the GEMINI_MODEL setting."
			);
		}
		if (statusCode >= 500) {
			return new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI service is temporarily unavailable. Please try again later."
			);
		}
		return new GeminiApiException(
				HttpStatus.BAD_GATEWAY,
				"Gemini API returned an error (HTTP " + statusCode + ")."
		);
	}

	private String extractTextFromGeminiResponse(String responseBody) {
		if (responseBody == null || responseBody.isBlank()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI returned an empty response."
			);
		}

		JsonNode root;
		try {
			root = objectMapper.readTree(responseBody);
		} catch (JacksonException ex) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI returned an unreadable response payload.",
					ex
			);
		}

		JsonNode candidates = root.path("candidates");
		if (!candidates.isArray() || candidates.isEmpty()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI did not return any analysis candidates."
			);
		}

		JsonNode parts = candidates.path(0).path("content").path("parts");
		if (!parts.isArray() || parts.isEmpty()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI returned a candidate with no content."
			);
		}

		JsonNode textNode = parts.path(0).path("text");
		if (!textNode.isString() || textNode.asString().isBlank()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI returned empty text content."
			);
		}

		return textNode.asString().trim();
	}

	String extractSanitizedErrorSummary(String responseBody) {
		if (responseBody == null || responseBody.isBlank()) {
			return "";
		}

		String summary = responseBody;
		try {
			JsonNode errorNode = objectMapper.readTree(responseBody).path("error");
			if (errorNode.isObject()) {
				String errorStatus = errorNode.path("status").isString() ? errorNode.path("status").asString().trim() : "";
				String errorMessage = errorNode.path("message").isString() ? errorNode.path("message").asString().trim() : "";
				if (!errorStatus.isEmpty() && !errorMessage.isEmpty()) {
					summary = errorStatus + " - " + errorMessage;
				} else if (!errorMessage.isEmpty()) {
					summary = errorMessage;
				} else if (!errorStatus.isEmpty()) {
					summary = errorStatus;
				}
			}
		} catch (JacksonException ignored) {
			// Fall back to sanitized raw body snippet for non-JSON error responses.
		}

		if (!apiKey.isEmpty()) {
			summary = summary.replace(apiKey, "[REDACTED]");
		}
		summary = KEY_QUERY_PARAM_PATTERN.matcher(summary).replaceAll("$1[REDACTED]");
		summary = CONTROL_WHITESPACE_PATTERN.matcher(summary).replaceAll(" ").trim();

		if (summary.length() > MAX_ERROR_LOG_LENGTH) {
			return summary.substring(0, MAX_ERROR_LOG_LENGTH) + "...";
		}
		return summary;
	}

	private String normalizeBaseUrl(String rawBaseUrl) {
		String effective = rawBaseUrl == null || rawBaseUrl.isBlank()
				? "https://generativelanguage.googleapis.com/v1beta"
				: rawBaseUrl.trim();
		while (effective.endsWith("/")) {
			effective = effective.substring(0, effective.length() - 1);
		}
		return effective;
	}
}
