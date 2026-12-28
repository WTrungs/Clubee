package com.clubee.server.modules.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class NotificationFlowIT {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

	private static final List<String> CATEGORIES = List.of("ANNOUNCEMENT", "TASK", "EVENT", "SESSION", "FINANCE",
		"POSITION", "TERM", "MEMBERSHIP", "RECRUITMENT", "ASSET");

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private PositionAssignmentRepository positionRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void clubAnnouncementReachesMembersRespectsChannelsAndStaysPrivate() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("not-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		Session an = signUp("not-an-" + marker + "@example.com", "Nguyễn Văn An");
		Session binh = signUp("not-binh-" + marker + "@example.com", "Đỗ Thị Bình");
		String clubId = createClub(president, "CLB Thông Báo " + marker);
		join(clubId, an, null);
		join(clubId, binh, null);
		String base = "/clubs/" + clubId;

		JsonNode defaults = json(binh.send("GET", "/me/notification-preferences", null));
		assertThat(defaults.path("version").asLong()).isZero();
		assertThat(defaults.path("categories").size()).isEqualTo(10);
		JsonNode saved = json(binh.send("PUT", "/me/notification-preferences", preferences("ANNOUNCEMENT", 0)));
		assertThat(saved.path("version").asLong()).isEqualTo(1);
		assertThat(saved.path("categories").get(0).path("email").asBoolean()).isFalse();
		assertThat(binh.send("PUT", "/me/notification-preferences", preferences("ANNOUNCEMENT", 0)).statusCode())
			.isEqualTo(409);

		JsonNode audiences = json(president.send("GET", base + "/announcement-audiences", null));
		assertThat(audiences.size()).isEqualTo(1);
		assertThat(audiences.get(0).path("kind").asString()).isEqualTo("CLUB");
		assertThat(audiences.get(0).path("label").asString()).isEqualTo("Toàn CLB");
		assertThat(audiences.get(0).path("recipientCount").asInt()).isEqualTo(2);
		assertThat(json(an.send("GET", base + "/announcement-audiences", null)).size()).isZero();
		String announcement = """
			{"audience": {"kind": "CLUB", "scopeId": "%s"}, "title": "Họp CLB tháng 12",
			 "body": "Tối thứ Sáu, phòng B2.", "sendEmail": true}
			""".formatted(clubId);
		HttpResponse<String> refused = an.send("POST", base + "/announcements", announcement);
		assertThat(refused.statusCode()).isEqualTo(403);
		assertThat(json(refused).path("code").asString()).isEqualTo("FORBIDDEN");

		HttpResponse<String> sent = president.send("POST", base + "/announcements", announcement);
		assertThat(sent.statusCode()).isEqualTo(201);
		String announcementId = json(sent).path("id").asString();
		assertThat(json(sent).path("recipientCount").asInt()).isEqualTo(2);
		assertThat(subjectsTo(an.email)).containsExactly("Clubee: Họp CLB tháng 12");
		assertThat(subjectsTo(binh.email)).isEmpty();

		assertThat(json(an.send("GET", "/me/notifications/unread-count", null)).path("count").asInt()).isEqualTo(1);
		JsonNode inbox = json(an.send("GET", "/me/notifications", null));
		JsonNode summary = inbox.path("content").get(0);
		assertThat(summary.path("id").asString()).isEqualTo(announcementId);
		assertThat(summary.path("kind").asString()).isEqualTo("MANUAL");
		assertThat(summary.path("clubName").asString()).startsWith("CLB Thông Báo");
		assertThat(summary.has("body")).isFalse();
		JsonNode detail = json(an.send("GET", "/me/notifications/" + announcementId, null));
		assertThat(detail.path("body").asString()).isEqualTo("Tối thứ Sáu, phòng B2.");
		assertThat(detail.path("sender").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(json(an.send("POST", "/me/notifications/" + announcementId + "/read", null)).path("readAt")
			.isNull()).isFalse();
		assertThat(json(an.send("GET", "/me/notifications/unread-count", null)).path("count").asInt()).isZero();
		assertThat(json(an.send("GET", "/me/notifications/" + UUID.randomUUID(), null)).path("code").asString())
			.isEqualTo("NOTIFICATION_NOT_FOUND");

		String receipts = base + "/announcements/" + announcementId + "/receipts";
		JsonNode readers = json(president.send("GET", receipts, null));
		assertThat(readers.path("totalElements").asInt()).isEqualTo(2);
		assertThat(readers.path("content").get(0).path("person").path("fullName").asString())
			.isEqualTo("Nguyễn Văn An");
		assertThat(json(president.send("GET", receipts + "?read=false", null)).path("totalElements").asInt())
			.isEqualTo(1);
		assertThat(json(an.send("GET", receipts, null)).path("detail").asString())
			.isEqualTo("Chỉ người gửi xem được ai đã đọc và ghim thông báo này.");
		JsonNode pinned = json(president.send("PUT", base + "/announcements/" + announcementId + "/pin",
			"{\"pinned\": true}"));
		assertThat(pinned.path("pinned").asBoolean()).isTrue();
		assertThat(pinned.path("allowedActions").get(0).asString()).isEqualTo("UNPIN");
		JsonNode mine = json(president.send("GET", "/me/sent-announcements", null)).path("content").get(0);
		assertThat(mine.path("recipientCount").asInt()).isEqualTo(2);
		assertThat(mine.path("readCount").asInt()).isEqualTo(1);
		assertThat(mine.path("audienceLabel").asString()).isEqualTo("Toàn CLB");

		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE club_id = ? AND account_id = ?",
			LocalDate.now(ClockConfig.ZONE), UUID.fromString(clubId), accountId(binh));
		JsonNode gone = json(binh.send("GET", "/me/notifications/" + announcementId, null));
		assertThat(gone.path("code").asString()).isEqualTo("NOT_A_MEMBER");
		assertThat(gone.path("detail").asString()).startsWith("Bạn không còn là thành viên CLB Thông Báo");
	}

	@Test
	void deviceTokenFollowsTheAccountSignedInOnThatPhone() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session an = signUp("not-device-an-" + marker + "@example.com", "Nguyễn Văn An");
		Session binh = signUp("not-device-binh-" + marker + "@example.com", "Đỗ Thị Bình");
		String body = "{\"token\": \"fcm:" + marker + "\", \"platform\": \"ANDROID\"}";

		assertThat(json(an.send("POST", "/me/device-tokens", body)).path("registered").asBoolean()).isTrue();
		assertThat(an.send("POST", "/me/device-tokens", body).statusCode()).isEqualTo(200);
		assertThat(binh.send("POST", "/me/device-tokens", body).statusCode()).isEqualTo(200);

		assertThat(jdbcTemplate.queryForList("SELECT account_id FROM notification_device_token WHERE token = ?",
			UUID.class, "fcm:" + marker)).containsExactly(accountId(binh));
	}

	@Test
	void financeAndContributionChangesNotifyTheRightPeople() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("not-fin-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		Session treasurer = signUp("not-fin-treasurer-" + marker + "@example.com", "Võ Thủ Quỹ");
		Session an = signUp("not-fin-an-" + marker + "@example.com", "Nguyễn Văn An");
		String clubId = createClub(president, "CLB Thu Chi " + marker);
		join(clubId, treasurer, PositionRole.TREASURER);
		join(clubId, an, null);
		String base = "/clubs/" + clubId;
		String fundId = json(an.send("GET", base + "/funds", null)).path("content").get(0).path("id").asString();

		JsonNode proposal = json(treasurer.send("POST", base + "/transactions", """
			{"fundId": "%s", "type": "EXPENSE", "amount": 400000, "category": "EQUIPMENT", "description": "Mua dây đàn",
			 "attachmentIds": []}
			""".formatted(fundId)));
		JsonNode request = json(president.send("GET", "/me/notifications?category=FINANCE", null)).path("content")
			.get(0);
		assertThat(request.path("title").asString()).isEqualTo("Khoản chi cần duyệt: Mua dây đàn");
		assertThat(request.path("target").path("type").asString()).isEqualTo("FINANCE");
		assertThat(request.path("target").path("id").asString()).isEqualTo(proposal.path("id").asString());
		String requestId = request.path("id").asString();
		assertThat(json(president.send("GET", "/me/notifications/" + requestId, null)).path("body").asString())
			.isEqualTo("400.000 đ từ Quỹ chung, đề xuất bởi Võ Thủ Quỹ.");
		assertThat(subjectsTo(president.email)).containsExactly("Clubee: Khoản chi cần duyệt: Mua dây đàn");
		assertThat(json(treasurer.send("GET", "/me/notifications/unread-count", null)).path("count").asInt())
			.isZero();
		assertThat(json(an.send("GET", "/me/notifications/unread-count", null)).path("count").asInt()).isZero();

		assertThat(president.send("POST", base + "/transactions/" + proposal.path("id").asString() + "/transitions",
			"{\"action\": \"APPROVE\", \"version\": %d}".formatted(proposal.path("version").asLong())).statusCode())
			.isEqualTo(200);
		assertThat(json(treasurer.send("GET", "/me/notifications", null)).path("content").get(0).path("title")
			.asString()).isEqualTo("Khoản chi đã được duyệt: Mua dây đàn");

		assertThat(president.send("POST", base + "/contribution-adjustments", """
			{"userId": "%s", "points": 5, "reason": "Hỗ trợ trực sự kiện"}
			""".formatted(accountId(an))).statusCode()).isEqualTo(201);
		JsonNode bonus = json(an.send("GET", "/me/notifications?category=MEMBERSHIP", null)).path("content").get(0);
		assertThat(bonus.path("title").asString()).isEqualTo("Bạn được cộng 5 điểm đóng góp");
		assertThat(bonus.path("target").path("type").asString()).isEqualTo("CONTRIBUTION");
		assertThat(an.send("POST", "/me/notifications/read-all", null).statusCode()).isEqualTo(204);
		assertThat(json(an.send("GET", "/me/notifications/unread-count", null)).path("count").asInt()).isZero();

		jdbcTemplate.update("UPDATE position_assignment SET revoked_at = now(), revoked_on = start_on - 1 WHERE club_id = ? AND account_id = ?",
			UUID.fromString(clubId), accountId(president));
		JsonNode hidden = json(president.send("GET", "/me/notifications/" + requestId, null));
		assertThat(hidden.path("code").asString()).isEqualTo("FORBIDDEN");
		assertThat(hidden.path("detail").asString())
			.isEqualTo("Bạn không còn quyền xem khoản thu chi này nên không xem được nội dung thông báo.");
	}

	private String preferences(String emailOff, long version) {
		String categories = CATEGORIES.stream()
			.map(category -> "{\"category\": \"%s\", \"email\": %s, \"push\": true}".formatted(category,
				!category.equals(emailOff)))
			.collect(Collectors.joining(", "));
		return "{\"categories\": [" + categories + "], \"version\": " + version + "}";
	}

	private List<String> subjectsTo(String email) {
		return jdbcTemplate.queryForList("SELECT subject FROM mail_outbox WHERE recipient = ? AND subject LIKE ? "
			+ "ORDER BY created_at", String.class, email, "Clubee: %");
	}

	private String createClub(Session president, String name) throws Exception {
		HttpResponse<String> created = president.send("POST", "/clubs", """
			{"name": "%s", "shortName": "TB", "field": "Học thuật", "description": "Câu lạc bộ thử thông báo."}
			""".formatted(name));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created).path("id").asString();
	}

	private UUID accountId(Session session) {
		return accountRepository.findByEmailIgnoreCase(session.email).orElseThrow().getId();
	}

	private void join(String clubId, Session session, PositionRole role) {
		UUID club = UUID.fromString(clubId);
		Account account = accountRepository.findByEmailIgnoreCase(session.email).orElseThrow();
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		membershipRepository.saveAndFlush(Membership.founder(club, account.getId(), today));
		if (role != null) {
			positionRepository.saveAndFlush(com.clubee.server.modules.org.TestPositionFixtures.standing(fixtureJdbc, fixtureRoles, fixtureTerms, club, account.getId(), role,
				ScopeType.CLUB, club, today));
		}
	}

	private Session signUp(String email, String fullName) throws Exception {
		Session session = new Session(email);
		session.send("GET", "/me", null);
		String credentials = """
			{"fullName": "%s", "email": "%s", "password": "matkhau123", %s}
			""".formatted(fullName, email, StudentFixtures.fields(email));
		assertThat(session.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		assertThat(session.send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
		return session;
	}

	private JsonNode json(HttpResponse<String> response) {
		return jsonMapper.readTree(response.body());
	}

	private final class Session {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

		private final String email;

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		Session(String email) {
			this.email = email;
		}

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1"
				+ path)).header("Content-Type", "application/json")
				.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(token -> request.header("X-XSRF-TOKEN", token));
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

	}

}
