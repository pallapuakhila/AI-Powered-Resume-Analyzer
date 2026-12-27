package com.resumeanalyzer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.resumeanalyzer.exception.GeminiApiException;

import tools.jackson.databind.ObjectMapper;

class GeminiClientTest {

	private static final String TEST_SECRET_KEY = "test-only-dummy-key-123";
	private static final Map<String, Object> SIMPLE_SCHEMA = Map.of("type", "OBJECT");
	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test
	void throwsServiceUnavailableWhenApiKeyMissing() {
		HttpClient httpClient = mock(HttpClient.class);
		GeminiClient client = new GeminiClient(
				"   ",
				"gemini-3.5-flash-lite",
				"https://generativelanguage.googleapis.com/v1beta",
				30,
				objectMapper,
				httpClient
		);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("GEMINI_API_KEY")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

		verifyNoInteractions(httpClient);
	}

	@Test
	@SuppressWarnings("unchecked")
	void sendsKeyInHeaderAndExtractsCandidateText() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(200);
		when(httpResponse.body()).thenReturn("""
				{
				  "candidates": [
				    {
				      "content": {
				        "parts": [
				          { "text": "{\\"candidateSummary\\":\\"Strong Java developer.\\"}" }
				        ]
				      }
				    }
				  ]
				}
				""");
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = new GeminiClient(
				TEST_SECRET_KEY,
				"gemini-3.5-flash-lite",
				"https://generativelanguage.googleapis.com/v1beta/",
				30,
				objectMapper,
				httpClient
		);

		String result = client.generateJsonContent("Analyze this resume", SIMPLE_SCHEMA);

		assertThat(result).isEqualTo("{\"candidateSummary\":\"Strong Java developer.\"}");

		ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
		verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
		HttpRequest sent = requestCaptor.getValue();
		assertThat(sent.uri().toString())
				.isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent")
				.doesNotContain(TEST_SECRET_KEY);
		assertThat(sent.headers().firstValue("x-goog-api-key")).contains(TEST_SECRET_KEY);
		assertThat(sent.headers().firstValue("Content-Type")).contains("application/json");
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsRateLimitToTooManyRequests() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(429);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("rate limit")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsUnauthorizedWithoutLeakingApiKey() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(403);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("authentication failed")
				.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(TEST_SECRET_KEY))
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsNotFoundModelErrorToBadGateway() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(404);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("GEMINI_MODEL")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsServerErrorToBadGateway() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(500);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("temporarily unavailable")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsTimeoutToGatewayTimeout() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenThrow(new HttpTimeoutException("timed out"));

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("timed out")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsIoExceptionToBadGateway() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenThrow(new IOException("network error"));

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("Unable to connect")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	@SuppressWarnings("unchecked")
	void rejectsEmptyCandidatesResponse() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(200);
		when(httpResponse.body()).thenReturn("{\"candidates\":[]}");
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("any analysis candidates")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	@SuppressWarnings("unchecked")
	void rejectsMalformedGeminiEnvelope() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(200);
		when(httpResponse.body()).thenReturn("not-json");
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("unreadable response")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapsServiceUnavailableAndPreservesClientMessageWithJsonErrorBody() throws Exception {
		HttpClient httpClient = mock(HttpClient.class);
		HttpResponse<String> httpResponse = mock(HttpResponse.class);
		when(httpResponse.statusCode()).thenReturn(503);
		when(httpResponse.body()).thenReturn("""
				{
				  "error": {
				    "code": 503,
				    "message": "This model is currently experiencing high demand.",
				    "status": "UNAVAILABLE"
				  }
				}
				""");
		when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
				.thenReturn(httpResponse);

		GeminiClient client = createClient(httpClient);

		assertThatThrownBy(() -> client.generateJsonContent("Analyze", SIMPLE_SCHEMA))
				.isInstanceOf(GeminiApiException.class)
				.hasMessage("Gemini AI service is temporarily unavailable. Please try again later.")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void extractSanitizedErrorSummaryFormatsGeminiJsonError() {
		GeminiClient client = createClient(mock(HttpClient.class));
		String body = """
				{
				  "error": {
				    "code": 503,
				    "status": "UNAVAILABLE",
				    "message": "The service is currently unavailable."
				  }
				}
				""";

		String summary = client.extractSanitizedErrorSummary(body);

		assertThat(summary).isEqualTo("UNAVAILABLE - The service is currently unavailable.");
	}

	@Test
	void extractSanitizedErrorSummaryRedactsApiKeyAndQueryParamAndNewlines() {
		GeminiClient client = createClient(mock(HttpClient.class));
		String body = "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"message\":\"Bad key "
				+ TEST_SECRET_KEY
				+ "\\nURL=https://example.com?key=AIzaFakeQuerySecret&x=1\\tmore\"}}";

		String summary = client.extractSanitizedErrorSummary(body);

		assertThat(summary)
				.doesNotContain(TEST_SECRET_KEY)
				.doesNotContain("AIzaFakeQuerySecret")
				.doesNotContain("\n")
				.doesNotContain("\r")
				.doesNotContain("\t")
				.contains("[REDACTED]")
				.contains("key=[REDACTED]");
	}

	@Test
	void extractSanitizedErrorSummaryHandlesNonJsonBlankAndTruncation() {
		GeminiClient client = createClient(mock(HttpClient.class));

		assertThat(client.extractSanitizedErrorSummary("   ")).isEmpty();
		assertThat(client.extractSanitizedErrorSummary(null)).isEmpty();
		assertThat(client.extractSanitizedErrorSummary("Upstream gateway\nerror"))
				.isEqualTo("Upstream gateway error");

		String longMessage = "X".repeat(600);
		String truncated = client.extractSanitizedErrorSummary(longMessage);
		assertThat(truncated).hasSize(503).endsWith("...");
	}

	private GeminiClient createClient(HttpClient httpClient) {
		return new GeminiClient(
				TEST_SECRET_KEY,
				"gemini-3.5-flash-lite",
				"https://generativelanguage.googleapis.com/v1beta",
				30,
				objectMapper,
				httpClient
		);
	}
}
