package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.entity.Notification;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;

@Component
class FcmClient {

	static final int TITLE_MAX = 200;

	static final int BODY_MAX = 500;

	private static final String CHANNEL_ID = "clubee-alerts";

	private static final String FCM_ERROR_TYPE = "type.googleapis.com/google.firebase.fcm.v1.FcmError";

	private static final String BAD_REQUEST_TYPE = "type.googleapis.com/google.rpc.BadRequest";

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

	private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

	private final FcmAccount account;

	private final JsonMapper jsonMapper;

	private final Clock clock;

	private final RestClient client;

	FcmClient(FcmAccount account, JsonMapper jsonMapper, Clock clock, @Value("${clubee.push.endpoint}") String endpoint) {
		this.account = account;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
		JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		requests.setReadTimeout(READ_TIMEOUT);
		this.client = RestClient.builder().baseUrl(endpoint).requestFactory(requests).build();
	}

	boolean isEnabled() {
		return account.isReady();
	}

	Optional<String> accessToken() {
		try {
			return Optional.of(account.accessToken());
		}
		catch (IOException ex) {
			return Optional.empty();
		}
	}

	PushResult send(String accessToken, String deviceToken, Notification notification) {
		try {
			return client.post()
				.uri("/v1/projects/{projectId}/messages:send", account.projectId())
				.headers(headers -> headers.setBearerAuth(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.body(messageOf(deviceToken, notification))
				.exchange((request, response) -> resultOf(response));
		}
		catch (ResourceAccessException ex) {
			return PushResult.unreachable("NETWORK");
		}
	}

	private byte[] messageOf(String deviceToken, Notification notification) {
		Map<String, Object> link = new HashMap<>();
		link.put("target", notification.target());
		link.put("category", notification.getCategory());
		return jsonMapper.writeValueAsBytes(Map.of("message", Map.of(
			"token", deviceToken,
			"notification", Map.of(
				"title", shorten(notification.getTitle(), TITLE_MAX),
				"body", shorten(notification.getBody(), BODY_MAX)),
			"data", Map.of("body", jsonMapper.writeValueAsString(link)),
			"android", Map.of(
				"priority", "HIGH",
				"notification", Map.of("channel_id", CHANNEL_ID, "tag", notification.getId().toString())))));
	}

	private PushResult resultOf(ClientHttpResponse response) throws IOException {
		int status = response.getStatusCode().value();
		if (response.getStatusCode().is2xxSuccessful()) {
			return PushResult.sent();
		}
		JsonNode body = errorOf(response);
		String code = codeOf(body.path("details"));
		if (code.equals("UNREGISTERED") || code.equals("INVALID_ARGUMENT") && blamesToken(body)) {
			return PushResult.tokenInvalid(code);
		}
		String error = code.isEmpty() ? "HTTP_" + status : code;
		if (status == 429 || status >= 500) {
			return PushResult.retry(error, retryAfter(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)));
		}
		return PushResult.rejected(error);
	}

	private JsonNode errorOf(ClientHttpResponse response) throws IOException {
		byte[] body = response.getBody().readAllBytes();
		try {
			return jsonMapper.readTree(body).path("error");
		}
		catch (JacksonException ex) {
			return MissingNode.getInstance();
		}
	}

	private static String codeOf(JsonNode details) {
		for (JsonNode detail : details) {
			if (FCM_ERROR_TYPE.equals(detail.path("@type").asString(""))) {
				return detail.path("errorCode").asString("");
			}
		}
		return "";
	}

	private static boolean blamesToken(JsonNode error) {
		List<String> fields = new ArrayList<>();
		for (JsonNode detail : error.path("details")) {
			if (BAD_REQUEST_TYPE.equals(detail.path("@type").asString(""))) {
				detail.path("fieldViolations").forEach(violation -> fields.add(violation.path("field").asString("")));
			}
		}
		if (fields.isEmpty()) {
			return error.path("message").asString("").contains("registration token");
		}
		return fields.stream().allMatch("message.token"::equals);
	}

	private Duration retryAfter(String value) {
		if (value == null) {
			return Duration.ZERO;
		}
		if (value.strip().matches("\\d{1,6}")) {
			return Duration.ofSeconds(Long.parseLong(value.strip()));
		}
		try {
			return Duration.between(clock.instant(),
				DateTimeFormatter.RFC_1123_DATE_TIME.parse(value.strip(), Instant::from));
		}
		catch (DateTimeParseException ex) {
			return Duration.ZERO;
		}
	}

	private static String shorten(String value, int max) {
		if (value.codePointCount(0, value.length()) <= max) {
			return value;
		}
		return value.substring(0, value.offsetByCodePoints(0, max - 1)) + "…";
	}

}
