package com.clubee.server.modules.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.SessionRevoker;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.notification.FakeFcm.Reply;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.notification.dto.RegisterDeviceTokenRequest;
import com.clubee.server.modules.notification.service.DeviceTokenService;
import com.clubee.server.modules.notification.service.PushDispatcher;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class PushOutboxIT {

	private static final FakeFcm FCM = new FakeFcm();

	private static final UUID CLUB_ID = UUID.randomUUID();

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private Notifier notifier;

	@Autowired
	private PushDispatcher dispatcher;

	@Autowired
	private DeviceTokenService deviceTokenService;

	@Autowired
	private SessionRevoker sessionRevoker;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@DynamicPropertySource
	static void fcmProperties(DynamicPropertyRegistry registry) {
		registry.add("clubee.push.endpoint", FCM::url);
		registry.add("clubee.push.service-account", FCM::serviceAccount);
	}

	@AfterAll
	static void stopFcm() {
		FCM.close();
	}

	@Test
	void notificationReachesThePhoneOnce() throws Exception {
		Phone an = signIn("an");

		notify("Việc mới", an);
		assertThat(rowsOf(an)).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "PENDING"));
		dispatcher.dispatchDue();
		dispatcher.dispatchDue();

		assertThat(FCM.messagesTo(an.token)).singleElement().satisfies(message ->
			assertThat(message.path("notification").path("title").asString()).isEqualTo("Việc mới"));
		assertThat(rowsOf(an)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("status", "SENT").containsEntry("attempts", 1).containsEntry("last_error", null));
	}

	@Test
	void rolledBackNotificationIsNeverPushed() throws Exception {
		Phone an = signIn("rollback");

		assertThatIllegalStateException().isThrownBy(() -> transactions.executeWithoutResult(status -> {
			notify("Không gửi", an);
			throw new IllegalStateException("rollback");
		}));
		dispatcher.dispatchDue();

		assertThat(rowsOf(an)).isEmpty();
		assertThat(FCM.messagesTo(an.token)).isEmpty();
	}

	@Test
	void temporaryErrorWaitsWhileTheOtherPhonesGetTheirs() throws Exception {
		Phone broken = signIn("loi");
		Phone fine = signIn("on");
		FCM.reply(broken.token, FakeFcm.UNAVAILABLE);

		notify("Họp CLB", broken);
		notify("Họp CLB", fine);
		dispatcher.dispatchDue();
		dispatcher.dispatchDue();

		assertThat(FCM.messagesTo(broken.token)).hasSize(1);
		assertThat(FCM.messagesTo(fine.token)).hasSize(1);
		assertThat(rowsOf(broken)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("status", "PENDING").containsEntry("attempts", 1).containsEntry("last_error", "UNAVAILABLE"));
	}

	@Test
	void deadTokenIsRemovedWithEverythingWaitingForIt() throws Exception {
		Phone an = signIn("het-han");
		FCM.reply(an.token, FakeFcm.UNREGISTERED);

		notify("Tin 1", an);
		notify("Tin 2", an);
		dispatcher.dispatchDue();

		assertThat(FCM.messagesTo(an.token)).hasSize(1);
		assertThat(devicesWith(an.token)).isEmpty();
		assertThat(rowsOf(an)).isEmpty();
	}

	@Test
	void signingOutStopsPushesOnThatPhoneOnly() throws Exception {
		Phone first = signIn("dang-xuat");
		Phone second = first.signInOnAnotherPhone();

		notify("Tin trước khi đăng xuất", first);
		assertThat(rowsOf(first)).hasSize(2);
		assertThat(first.send("POST", "/auth/logout", null).statusCode()).isEqualTo(204);
		dispatcher.dispatchDue();
		notify("Tin sau khi đăng xuất", first);
		dispatcher.dispatchDue();

		assertThat(devicesWith(first.token)).isEmpty();
		assertThat(FCM.messagesTo(first.token)).isEmpty();
		assertThat(FCM.messagesTo(second.token)).hasSize(2);
	}

	@Test
	void revokedSessionsLoseTheirPhones() throws Exception {
		Phone an = signIn("thu-hoi");

		sessionRevoker.revokeAll(an.accountId);

		assertThat(devicesWith(an.token)).isEmpty();
	}

	@Test
	void changingThePasswordKeepsOnlyThePhoneInUse() throws Exception {
		Phone inUse = signIn("doi-mat-khau");
		Phone other = inUse.signInOnAnotherPhone();

		assertThat(inUse.send("POST", "/me/password",
			"{\"currentPassword\": \"matkhau123\", \"newPassword\": \"matkhau456\"}").statusCode()).isEqualTo(204);

		assertThat(devicesWith(inUse.token)).hasSize(1);
		assertThat(devicesWith(other.token)).isEmpty();
	}

	@Test
	void phoneHandedToAnotherAccountDoesNotGetTheOldPushes() throws Exception {
		Phone an = signIn("may-cu");
		Phone binh = signIn("may-moi");

		notify("Của An", an);
		binh.register(an.token);
		dispatcher.dispatchDue();
		notify("Của Bình", binh);
		dispatcher.dispatchDue();

		assertThat(rowsOf(an)).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "SKIPPED"));
		assertThat(FCM.messagesTo(an.token)).singleElement().satisfies(message ->
			assertThat(message.path("notification").path("title").asString()).isEqualTo("Của Bình"));
	}

	@Test
	void pushBeingSentIsSkippedByAnotherDispatcher() throws Exception {
		Phone an = signIn("song-song");
		CountDownLatch sending = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		FCM.reply(an.token, Reply.okAfter(() -> {
			sending.countDown();
			await(release);
		}));
		notify("Một lần", an);

		CompletableFuture<Void> first = CompletableFuture.runAsync(dispatcher::dispatchDue);
		assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();
		CompletableFuture.runAsync(dispatcher::dispatchDue).get(10, TimeUnit.SECONDS);
		release.countDown();
		first.get(10, TimeUnit.SECONDS);

		assertThat(FCM.messagesTo(an.token)).hasSize(1);
		assertThat(rowsOf(an)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("status", "SENT").containsEntry("attempts", 1));
	}

	@Test
	void signingOutWhileANotificationIsWrittenNeitherBreaksNorDelaysIt() throws Exception {
		Phone an = signIn("cung-luc");
		CountDownLatch deleted = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		CompletableFuture<Void> signOut = CompletableFuture.runAsync(() ->
			transactions.executeWithoutResult(status -> {
				jdbcTemplate.update("DELETE FROM spring_session WHERE principal_name = ?", an.accountId.toString());
				deleted.countDown();
				await(release);
			}));
		assertThat(deleted.await(10, TimeUnit.SECONDS)).isTrue();
		try {
			CompletableFuture.runAsync(() -> notify("Vẫn lưu", an)).get(10, TimeUnit.SECONDS);
		}
		finally {
			release.countDown();
		}
		signOut.get(10, TimeUnit.SECONDS);

		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notification_recipient WHERE account_id = ?",
			Integer.class, an.accountId)).isEqualTo(1);
		assertThat(rowsOf(an)).isEmpty();
	}

	@Test
	void endedSessionCannotRegisterAPhone() throws Exception {
		Phone an = signIn("phien-cu");
		String token = "fcm:" + UUID.randomUUID();

		assertThatExceptionOfType(BusinessException.class)
			.isThrownBy(() -> deviceTokenService.register(an.accountId, UUID.randomUUID().toString(),
				new RegisterDeviceTokenRequest(token, "ANDROID")))
			.satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
		assertThat(devicesWith(token)).isEmpty();
	}

	private void notify(String title, Phone recipient) {
		notifier.notify(List.of(recipient.accountId), new Notice(CLUB_ID, NotificationCategory.TASK, title, "Nội dung",
			NotificationTarget.club(CLUB_ID), null));
	}

	private List<Map<String, Object>> rowsOf(Phone phone) {
		return jdbcTemplate.queryForList("SELECT status, attempts, last_error FROM push_outbox WHERE account_id = ?",
			phone.accountId);
	}

	private List<UUID> devicesWith(String token) {
		return jdbcTemplate.queryForList("SELECT id FROM notification_device_token WHERE token = ?", UUID.class, token);
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(30, TimeUnit.SECONDS);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	private Phone signIn(String name) throws Exception {
		String email = "push-" + name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		String credentials = """
			{"fullName": "Nguyễn Văn An", "email": "%s", "password": "matkhau123", %s}
			""".formatted(email, StudentFixtures.fields(email));
		Phone phone = new Phone(credentials);
		phone.send("GET", "/me", null);
		assertThat(phone.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		phone.accountId = account.getId();
		phone.signIn();
		return phone;
	}

	private final class Phone {

		private final String credentials;

		private final String token = "fcm:" + UUID.randomUUID();

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		private UUID accountId;

		private Phone(String credentials) {
			this.credentials = credentials;
		}

		private Phone signInOnAnotherPhone() throws Exception {
			Phone other = new Phone(credentials);
			other.accountId = accountId;
			other.send("GET", "/me", null);
			other.signIn();
			return other;
		}

		private void signIn() throws Exception {
			assertThat(send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
			register(token);
		}

		private void register(String deviceToken) throws Exception {
			assertThat(send("POST", "/me/device-tokens",
				"{\"token\": \"" + deviceToken + "\", \"platform\": \"ANDROID\"}").statusCode()).isEqualTo(200);
		}

		private HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
				.header("Content-Type", "application/json")
				.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(csrf -> request.header("X-XSRF-TOKEN", csrf));
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

	}

}
