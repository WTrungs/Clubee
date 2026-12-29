package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.notification.FakeFcm;
import com.clubee.server.modules.notification.FakeFcm.Reply;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.entity.Notification;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class FcmClientTest {

	private static final String DEVICE = "fcm:device";

	private static final UUID TASK_ID = UUID.randomUUID();

	private final JsonMapper jsonMapper = new JsonMapper();

	private FakeFcm fcm;

	private FcmClient client;

	@BeforeEach
	void setUp() {
		fcm = new FakeFcm();
		client = client(fcm.serviceAccount());
	}

	@AfterEach
	void tearDown() {
		fcm.close();
	}

	@Test
	void messageCarriesTheLinkTheAppReads() {
		Notification notification = notification("Việc mới: Đặt phòng", "Hạn 30/12.",
			NotificationTarget.task(NotificationFixtures.CLUB_ID, TASK_ID));

		assertThat(client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification)).isEqualTo(PushResult.sent());

		FakeFcm.Request request = fcm.requests().getFirst();
		assertThat(request.method()).isEqualTo("POST");
		assertThat(request.path()).isEqualTo("/v1/projects/clubee-test/messages:send");
		assertThat(request.authorization()).isEqualTo("Bearer " + FakeFcm.ACCESS_TOKEN);
		JsonNode message = request.body().path("message");
		assertThat(message.path("token").asString()).isEqualTo(DEVICE);
		assertThat(message.path("notification").path("title").asString()).isEqualTo("Việc mới: Đặt phòng");
		assertThat(message.path("notification").path("body").asString()).isEqualTo("Hạn 30/12.");
		assertThat(message.path("android").path("priority").asString()).isEqualTo("HIGH");
		assertThat(message.path("android").path("notification").path("channel_id").asString()).isEqualTo("clubee-alerts");
		assertThat(message.path("android").path("notification").path("tag").asString())
			.isEqualTo(notification.getId().toString());
		assertThat(message.path("data").propertyNames()).containsExactly("body");
		assertThat(message.path("data").path("body").isString()).isTrue();
		assertThat(jsonMapper.readTree(message.path("data").path("body").asString())).isEqualTo(jsonMapper.readTree("""
			{"target": {"type": "TASK", "clubId": "%s", "id": "%s"}, "category": "TASK"}
			""".formatted(NotificationFixtures.CLUB_ID, TASK_ID)));
	}

	@Test
	void notificationWithoutTargetStillHasALink() {
		client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification("Tin", "", null));

		JsonNode message = fcm.messagesTo(DEVICE).getFirst();
		assertThat(message.path("notification").path("body").asString()).isEmpty();
		assertThat(jsonMapper.readTree(message.path("data").path("body").asString()))
			.isEqualTo(jsonMapper.readTree("{\"target\": null, \"category\": \"TASK\"}"));
	}

	@Test
	void longTextIsCutToStayUnderTheFcmLimit() {
		client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification("🎸".repeat(500), "ế".repeat(5000),
			new NotificationTarget(NotificationTarget.club(null).type(), UUID.randomUUID(), "x".repeat(100))));

		JsonNode content = fcm.messagesTo(DEVICE).getFirst().path("notification");
		assertThat(content.path("title").asString().codePointCount(0, content.path("title").asString().length()))
			.isEqualTo(FcmClient.TITLE_MAX);
		assertThat(content.path("body").asString()).hasSize(FcmClient.BODY_MAX).endsWith("ế…");
		assertThat(fcm.requests().getFirst().size()).isLessThan(4096);
	}

	@ParameterizedTest
	@MethodSource("deadTokens")
	void tokenThatFcmNoLongerAcceptsIsReported(Reply reply, String error) {
		fcm.reply(DEVICE, reply);

		assertThat(client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification())).isEqualTo(PushResult.tokenInvalid(error));
	}

	private static Stream<Arguments> deadTokens() {
		return Stream.of(
			Arguments.of(FakeFcm.UNREGISTERED, "UNREGISTERED"),
			Arguments.of(Reply.error(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT", "",
				"The registration token is not a valid FCM registration token"), "INVALID_ARGUMENT"),
			Arguments.of(Reply.error(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT", violation("message.token")),
				"INVALID_ARGUMENT"));
	}

	@ParameterizedTest
	@MethodSource("refusals")
	void configurationErrorsNeverBlameTheToken(Reply reply, String error) {
		fcm.reply(DEVICE, reply);

		assertThat(client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification())).isEqualTo(PushResult.rejected(error));
	}

	private static Stream<Arguments> refusals() {
		return Stream.of(
			Arguments.of(Reply.error(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT", violation("message.data")),
				"INVALID_ARGUMENT"),
			Arguments.of(Reply.error(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT", "", "Android message is too big"),
				"INVALID_ARGUMENT"),
			Arguments.of(Reply.raw(400, "{\"error\": {\"code\": 400, \"status\": \"INVALID_ARGUMENT\"}}"), "HTTP_400"),
			Arguments.of(Reply.raw(401, "{\"error\": {\"code\": 401, \"status\": \"UNAUTHENTICATED\"}}"), "HTTP_401"),
			Arguments.of(Reply.error(403, "PERMISSION_DENIED", "SENDER_ID_MISMATCH", ""), "SENDER_ID_MISMATCH"),
			Arguments.of(Reply.raw(404, "{\"error\": {\"code\": 404, \"status\": \"NOT_FOUND\"}}"), "HTTP_404"));
	}

	@ParameterizedTest
	@MethodSource("temporaryErrors")
	void temporaryErrorsAreRetriedAsFcmAsks(Reply reply, String error, Duration retryAfter) {
		fcm.reply(DEVICE, reply);

		assertThat(client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification())).isEqualTo(PushResult.retry(error, retryAfter));
	}

	private static Stream<Arguments> temporaryErrors() {
		return Stream.of(
			Arguments.of(Reply.error(429, "RESOURCE_EXHAUSTED", "QUOTA_EXCEEDED", "").retryAfter("120"), "QUOTA_EXCEEDED",
				Duration.ofMinutes(2)),
			Arguments.of(FakeFcm.UNAVAILABLE.retryAfter("Fri, 18 Dec 2026 03:30:00 GMT"), "UNAVAILABLE",
				Duration.ofMinutes(30)),
			Arguments.of(FakeFcm.UNAVAILABLE.retryAfter("sau này"), "UNAVAILABLE", Duration.ZERO),
			Arguments.of(FakeFcm.UNAVAILABLE.retryAfter("99999999999999999999"), "UNAVAILABLE", Duration.ZERO),
			Arguments.of(Reply.raw(500, "<html>lỗi</html>"), "HTTP_500", Duration.ZERO),
			Arguments.of(Reply.raw(502, ""), "HTTP_502", Duration.ZERO));
	}

	@Test
	void accessTokenIsReusedUntilItExpires() {
		assertThat(client.accessToken()).contains(FakeFcm.ACCESS_TOKEN);
		assertThat(client.accessToken()).contains(FakeFcm.ACCESS_TOKEN);

		assertThat(fcm.accessTokenRequests()).isEqualTo(1);
	}

	@Test
	void failedAccessTokenIsLeftToTheQueueToRetry() {
		fcm.refuseKey();

		assertThat(client.accessToken()).isEmpty();
		assertThat(fcm.accessTokenRequests()).isEqualTo(1);
	}

	@Test
	void lostConnectionIsUnreachable() {
		fcm.reply(DEVICE, FakeFcm.UNAVAILABLE);
		client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification());
		fcm.close();

		assertThat(client.send(FakeFcm.ACCESS_TOKEN, DEVICE, notification())).isEqualTo(PushResult.unreachable("NETWORK"));
	}

	@Test
	void missingOrBrokenKeyTurnsPushOffWithoutPrintingIt(CapturedOutput output) {
		String notJson = encode("khong-phai-json");
		String otherType = encode("{\"type\": \"authorized_user\", \"client_secret\": \"bi-mat\"}");
		String brokenPrivateKey = encode("""
			{"type": "service_account", "project_id": "clubee-test", "client_email": "a@b.c", "client_id": "1",
			 "private_key_id": "1", "private_key": "bi-mat"}
			""");

		assertThat(client("").isEnabled()).isFalse();
		assertThat(output).contains("FCM_SERVICE_ACCOUNT_BASE64 is not set");
		for (String key : new String[] {"%%%", notJson, otherType, brokenPrivateKey, fcm.serviceAccountWithoutProject()}) {
			assertThat(client(key).isEnabled()).isFalse();
			assertThat(output).doesNotContain(key);
		}
		assertThat(output).contains("is not a valid service account key").doesNotContain("bi-mat", "khong-phai-json");
		assertThat(client.isEnabled()).isTrue();
	}

	private FcmClient client(String serviceAccount) {
		return new FcmClient(new FcmAccount(serviceAccount), jsonMapper,
			Clock.fixed(NotificationFixtures.NOW, ClockConfig.ZONE), fcm.url());
	}

	private static Notification notification() {
		return notification("Tiêu đề", "Nội dung", null);
	}

	private static Notification notification(String title, String body, NotificationTarget target) {
		return NotificationFixtures.persisted(Notification.system(new Notice(NotificationFixtures.CLUB_ID,
			NotificationCategory.TASK, title, body, target, null)), NotificationFixtures.NOW);
	}

	private static String violation(String field) {
		return """
			, {"@type": "type.googleapis.com/google.rpc.BadRequest",
			   "fieldViolations": [{"field": "%s", "description": "Sai"}]}
			""".formatted(field);
	}

	private static String encode(String value) {
		return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
	}

}
