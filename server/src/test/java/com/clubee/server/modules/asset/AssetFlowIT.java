package com.clubee.server.modules.asset;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.asset.service.AssetOverdueScheduler;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class AssetFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private AssetOverdueScheduler overdueScheduler;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void createLoanReturnAndRecordIncidentFlow() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("asset-founder-" + marker + "@example.com");
		Session outsider = signUp("asset-outsider-" + marker + "@example.com");

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Nhạc cụ %s", "shortName": "NC", "field": "Âm nhạc", "description": "CLB âm nhạc sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		assertThat(outsider.send("GET", "/clubs/" + clubId + "/assets", null).statusCode()).isEqualTo(403);

		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/assets", """
			{
				"name": "Đàn Guitar %s",
				"category": "INSTRUMENT",
				"unitValue": 1200000,
				"location": "Phòng CLB A101",
				"custodianId": null,
				"note": "Đàn mới",
				"quantities": {"good": 3, "damaged": 0, "lost": 0, "disposed": 0}
			}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String assetId = json(created).path("id").asString();
		assertThat(json(created).path("available").asInt()).isEqualTo(3);

		LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
		HttpResponse<String> loanRes = founder.send("POST", "/clubs/" + clubId + "/assets/" + assetId + "/loans", """
			{
				"quantity": 2,
				"purpose": "Tập luyện cho đêm nhạc mùa thu",
				"borrowOn": "%s",
				"dueOn": "%s"
			}
			""".formatted(today, today.plusDays(5)));
		assertThat(loanRes.statusCode()).isEqualTo(201);
		JsonNode loan = json(loanRes);
		String loanId = loan.path("id").asString();
		long loanVersion = loan.path("version").asLong();

		HttpResponse<String> approved = founder.send("POST", "/clubs/" + clubId + "/asset-loans/" + loanId + "/approval", """
			{"version": %d}
			""".formatted(loanVersion));
		assertThat(approved.statusCode()).isEqualTo(200);
		assertThat(json(approved).path("status").asString()).isEqualTo("ON_LOAN");

		JsonNode duringLoan = json(founder.send("GET", "/clubs/" + clubId + "/assets/" + assetId, null));
		assertThat(duringLoan.path("onLoan").asInt()).isEqualTo(2);
		assertThat(duringLoan.path("available").asInt()).isEqualTo(1);

		long approvedVersion = json(approved).path("version").asLong();
		HttpResponse<String> returned = founder.send("POST", "/clubs/" + clubId + "/asset-loans/" + loanId + "/return", """
			{
				"good": 1,
				"damaged": 1,
				"lost": 0,
				"note": "Bị đứt dây và trầy thùng đàn",
				"incident": {"resolution": "REPAIR", "resolutionNote": "Mang đi sửa tại tiệm", "photoIds": []},
				"version": %d
			}
			""".formatted(approvedVersion));
		assertThat(returned.statusCode()).isEqualTo(200);
		assertThat(json(returned).path("status").asString()).isEqualTo("RETURNED");

		JsonNode afterReturn = json(founder.send("GET", "/clubs/" + clubId + "/assets/" + assetId, null));
		assertThat(afterReturn.path("quantities").path("good").asInt()).isEqualTo(2);
		assertThat(afterReturn.path("quantities").path("damaged").asInt()).isEqualTo(1);
		assertThat(afterReturn.path("onLoan").asInt()).isEqualTo(0);

		JsonNode incidents = json(founder.send("GET", "/clubs/" + clubId + "/asset-incidents?assetId=" + assetId, null));
		assertThat(incidents.path("totalElements").asInt()).isEqualTo(1);
		assertThat(incidents.path("content").get(0).path("kind").asString()).isEqualTo("DAMAGED");
	}

	@Test
	void loansFollowTheirProgramPriorityAndDays() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "loan-member-" + marker + "@example.com";
		Session founder = signUp("loan-founder-" + marker + "@example.com", "Lê Hà");
		Session member = signUp(memberEmail, "Đỗ Khánh");
		String clubId = json(founder.send("POST", "/clubs", """
			{"name": "CLB Sân khấu %s", "shortName": "SK", "field": "Nghệ thuật", "description": "CLB kịch sinh viên."}
			""".formatted(marker))).path("id").asString();
		membershipRepository.saveAndFlush(Membership.founder(UUID.fromString(clubId),
			accountRepository.findByEmailIgnoreCase(memberEmail).orElseThrow().getId(), LocalDate.now(ClockConfig.ZONE)));
		String club = "/clubs/" + clubId;
		LocalDate today = LocalDate.now(ClockConfig.ZONE);

		String eventId = created(founder, club + "/events", """
			{"name": "Đêm kịch", "description": "Diễn kịch cuối năm.", "startAt": "%s", "endAt": "%s",
			 "format": "OFFLINE", "location": "Hội trường lớn", "capacity": 50, "openToGuests": false}
			""".formatted(at(today.plusDays(10), 18), at(today.plusDays(10), 21))).path("id").asString();
		String sessionId = createSession(founder, club, "Tập kịch", today.plusDays(3)).path("id").asString();
		JsonNode cancelled = createSession(founder, club, "Buổi bị hủy", today.plusDays(4));
		assertThat(founder.send("POST", club + "/sessions/" + cancelled.path("id").asString() + "/cancellation", """
			{"reason": "Phòng tập bận cả ngày", "version": %d}
			""".formatted(cancelled.path("version").asLong())).statusCode()).isEqualTo(200);
		createSession(founder, club, "Buổi còn xa", today.plusDays(61));

		JsonNode programs = json(member.send("GET", club + "/asset-loan-programs", null));
		assertThat(programs.size()).isEqualTo(2);
		assertThat(programs.get(0).path("type").asString()).isEqualTo("SESSION");
		assertThat(programs.get(0).path("id").asString()).isEqualTo(sessionId);
		assertThat(programs.get(0).path("name").asString())
			.isEqualTo("Tập kịch ngày " + DateText.date(today.plusDays(3)));
		assertThat(programs.get(1).path("type").asString()).isEqualTo("EVENT");
		assertThat(programs.get(1).path("id").asString()).isEqualTo(eventId);
		assertThat(programs.get(1).path("startOn").asString()).isEqualTo(today.plusDays(10).toString());

		assertThat(member.send("GET", club + "/asset-custodian-candidates", null).statusCode()).isEqualTo(403);
		JsonNode candidates = json(founder.send("GET", club + "/asset-custodian-candidates?q=khanh", null));
		assertThat(candidates.size()).isEqualTo(1);
		assertThat(candidates.get(0).path("fullName").asString()).isEqualTo("Đỗ Khánh");

		String assetId = created(founder, club + "/assets", """
			{"name": "Loa kéo", "category": "OTHER", "unitValue": 3000000, "location": "Kho", "note": "",
			 "quantities": {"good": 1, "damaged": 0, "lost": 0, "disposed": 0}}
			""").path("id").asString();
		String loans = club + "/assets/" + assetId + "/loans";
		JsonNode personal = created(member, loans, loan(today.plusDays(1), today.plusDays(2), "null", "null"));
		JsonNode forEvent = created(founder, loans,
			loan(today.plusDays(2), today.plusDays(3), "\"EVENT\"", "\"" + eventId + "\""));
		assertThat(forEvent.path("program").path("name").asString()).isEqualTo("Đêm kịch");
		assertThat(personal.path("priority").isNull()).isTrue();

		JsonNode pending = json(founder.send("GET", club + "/asset-loans?status=PENDING", null)).path("content");
		assertThat(pending.get(0).path("id").asString()).isEqualTo(forEvent.path("id").asString());
		assertThat(pending.get(0).path("priority").path("enough").asBoolean()).isTrue();
		assertThat(pending.get(1).path("priority").path("enough").asBoolean()).isFalse();
		assertThat(pending.get(1).path("approveConflicts").get(0).path("borrower").path("fullName").asString())
			.isEqualTo("Lê Hà");

		String personalPath = club + "/asset-loans/" + personal.path("id").asString();
		HttpResponse<String> conflict = founder.send("POST", personalPath + "/approval", """
			{"version": %d}
			""".formatted(personal.path("version").asLong()));
		assertThat(conflict.statusCode()).isEqualTo(422);
		assertThat(json(conflict).path("code").asString()).isEqualTo("PRIORITY_CONFLICT");
		assertThat(json(conflict).path("detail").asString()).contains("Lê Hà");
		JsonNode approved = json(founder.send("POST", personalPath + "/approval", """
			{"version": %d, "acknowledgeConflicts": true}
			""".formatted(personal.path("version").asLong())));
		assertThat(approved.path("status").asString()).isEqualTo("ON_LOAN");
		assertThat(approved.path("awaitingPickup").asBoolean()).isTrue();
		assertThat(json(founder.send("GET", personalPath, null)).path("version").asLong())
			.isEqualTo(approved.path("version").asLong());
		assertThat(json(member.send("GET", club + "/assets/" + assetId, null)).path("available").asInt()).isEqualTo(1);

		String eventLoanPath = club + "/asset-loans/" + forEvent.path("id").asString();
		HttpResponse<String> taken = founder.send("POST", eventLoanPath + "/approval", """
			{"version": %d, "acknowledgeConflicts": true}
			""".formatted(forEvent.path("version").asLong()));
		assertThat(taken.statusCode()).isEqualTo(422);
		assertThat(json(taken).path("code").asString()).isEqualTo("NOT_ENOUGH_AVAILABLE");

		JsonNode later = created(member, loans, loan(today.plusDays(3), today.plusDays(4), "null", "null"));
		assertThat(founder.send("POST", club + "/asset-loans/" + later.path("id").asString() + "/approval", """
			{"version": %d, "acknowledgeConflicts": true}
			""".formatted(later.path("version").asLong())).statusCode()).isEqualTo(200);

		String withdrawal = "{\"version\": %d}".formatted(forEvent.path("version").asLong());
		HttpResponse<String> notMine = member.send("POST", eventLoanPath + "/withdrawal", withdrawal);
		assertThat(notMine.statusCode()).isEqualTo(404);
		assertThat(json(notMine).path("code").asString()).isEqualTo("LOAN_NOT_FOUND");
		JsonNode withdrawn = json(founder.send("POST", eventLoanPath + "/withdrawal", withdrawal));
		assertThat(withdrawn.path("status").asString()).isEqualTo("WITHDRAWN");
		assertThat(withdrawn.path("withdrawnAt").isNull()).isFalse();
		JsonNode listed = json(founder.send("GET", club + "/asset-loans?status=WITHDRAWN&kind=PROGRAM", null));
		assertThat(listed.path("totalElements").asInt()).isEqualTo(1);
		assertThat(listed.path("content").get(0).path("version").asLong())
			.isEqualTo(withdrawn.path("version").asLong());

		moveIntoThePast("club_event", eventId);
		moveIntoThePast("club_session", sessionId);
		assertThat(json(member.send("GET", club + "/asset-loan-programs", null)).size()).isZero();
		for (String[] ended : new String[][] {{"EVENT", eventId}, {"SESSION", sessionId}}) {
			HttpResponse<String> late = member.send("POST", loans, loan(today.plusDays(5), today.plusDays(6),
				"\"" + ended[0] + "\"", "\"" + ended[1] + "\""));
			assertThat(late.statusCode()).isEqualTo(400);
			assertThat(json(late).path("errors").get(0).path("field").asString()).isEqualTo("programId");
		}
	}

	@Test
	void loanNoticesReachTheRightPeopleAndOverdueIsReportedOnce() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "overdue-member-" + marker + "@example.com";
		Session founder = signUp("overdue-founder-" + marker + "@example.com", "Lê Hà");
		Session member = signUp(memberEmail, "Đỗ Khánh");
		String clubId = json(founder.send("POST", "/clubs", """
			{"name": "CLB Quá hạn %s", "shortName": "QH", "field": "Nghệ thuật", "description": "CLB kịch sinh viên."}
			""".formatted(marker))).path("id").asString();
		UUID memberId = accountRepository.findByEmailIgnoreCase(memberEmail).orElseThrow().getId();
		membershipRepository.saveAndFlush(
			Membership.founder(UUID.fromString(clubId), memberId, LocalDate.now(ClockConfig.ZONE)));
		String club = "/clubs/" + clubId;
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		String assetId = created(founder, club + "/assets", """
			{"name": "Loa kéo", "category": "OTHER", "unitValue": 3000000, "location": "Kho", "note": "",
			 "quantities": {"good": 2, "damaged": 0, "lost": 0, "disposed": 0}}
			""").path("id").asString();
		String loans = club + "/assets/" + assetId + "/loans";

		JsonNode refused = created(member, loans, loan(today, today.plusDays(1), "null", "null"));
		assertThat(titlesOf(founder, "ASSET")).containsExactly("Đỗ Khánh xin mượn 1 Loa kéo");
		assertThat(json(openNotice(founder, "Đỗ Khánh xin mượn 1 Loa kéo")).path("body").asString())
			.isEqualTo("Mượn loa cho buổi diễn");
		assertThat(founder.send("POST", club + "/asset-loans/" + refused.path("id").asString() + "/rejection", """
			{"version": %d, "reason": "Loa đang bảo trì"}
			""".formatted(refused.path("version").asLong())).statusCode()).isEqualTo(200);
		JsonNode loan = created(member, loans, loan(today, today.plusDays(1), "null", "null"));
		String loanPath = club + "/asset-loans/" + loan.path("id").asString();
		JsonNode approved = json(founder.send("POST", loanPath + "/approval", """
			{"version": %d, "acknowledgeConflicts": false}
			""".formatted(loan.path("version").asLong())));

		overdueScheduler.sweep();
		assertThat(titlesOf(member, "ASSET")).containsExactly(
			"Đã giao 1 Loa kéo cho bạn", "Yêu cầu mượn Loa kéo bị từ chối");
		jdbcTemplate.update("UPDATE asset_loan SET borrow_on = ?, due_on = ? WHERE id = ?",
			today.minusDays(3), today.minusDays(1), UUID.fromString(loan.path("id").asString()));
		overdueScheduler.sweep();
		overdueScheduler.sweep();

		assertThat(titlesOf(member, "ASSET")).filteredOn("Đã quá hạn trả 1 Loa kéo"::equals).hasSize(1);
		assertThat(titlesOf(founder, "ASSET")).filteredOn("Đỗ Khánh quá hạn trả 1 Loa kéo"::equals).hasSize(1);
		assertThat(json(openNotice(founder, "Đỗ Khánh quá hạn trả 1 Loa kéo")).path("body").asString())
			.isEqualTo("Hạn trả là ngày " + DateText.date(today.minusDays(1)) + ".");
		assertThat(json(founder.send("GET", loanPath, null)).path("version").asLong())
			.isEqualTo(approved.path("version").asLong());
		assertThat(founder.send("POST", loanPath + "/return", """
			{"good": 1, "damaged": 0, "lost": 0, "note": "", "incident": null, "version": %d}
			""".formatted(approved.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(titlesOf(member, "ASSET")).contains("CLB đã nhận lại 1 Loa kéo");

		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE club_id = ? AND account_id = ?",
			today, UUID.fromString(clubId), memberId);
		HttpResponse<String> hidden = openNotice(member, "CLB đã nhận lại 1 Loa kéo");
		assertThat(hidden.statusCode()).isEqualTo(403);
		assertThat(json(hidden).path("detail").asString()).startsWith("Bạn không còn quyền xem lượt mượn này");
	}

	private void moveIntoThePast(String table, String id) {
		Instant now = Instant.now();
		assertThat(jdbcTemplate.update("UPDATE " + table + " SET start_at = ?, end_at = ? WHERE id = ?",
			now.minusSeconds(7200).atOffset(ZoneOffset.UTC), now.minusSeconds(60).atOffset(ZoneOffset.UTC),
			UUID.fromString(id))).isEqualTo(1);
	}

	private JsonNode createSession(Session author, String club, String title, LocalDate day) throws Exception {
		return created(author, club + "/sessions", """
			{"scopeType": "CLUB", "departmentId": null, "title": "%s", "description": "Buổi tập của CLB.",
			 "startAt": "%s", "endAt": "%s", "location": "Phòng B201", "capacity": null, "registrationDeadline": null}
			""".formatted(title, at(day, 18), at(day, 20)));
	}

	private static String loan(LocalDate borrowOn, LocalDate dueOn, String programType, String programId) {
		return """
			{"quantity": 1, "purpose": "Mượn loa cho buổi diễn", "borrowOn": "%s", "dueOn": "%s",
			 "programType": %s, "programId": %s}
			""".formatted(borrowOn, dueOn, programType, programId);
	}

	private static Instant at(LocalDate day, int hour) {
		return day.atTime(hour, 0).atZone(ClockConfig.ZONE).toInstant();
	}

	private JsonNode created(Session author, String path, String body) throws Exception {
		HttpResponse<String> response = author.send("POST", path, body);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return json(response);
	}

	private Session signUp(String email) throws Exception {
		return signUp(email, "Nguyễn Văn A");
	}

	private Session signUp(String email, String fullName) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "%s", "email": "%s", "password": "Password123", %s}
			""".formatted(fullName, email, StudentFixtures.fields(email)));
		assertThat(register.statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		HttpResponse<String> login = session.send("POST", "/auth/login", """
			{"email": "%s", "password": "Password123"}
			""".formatted(email));
		assertThat(login.statusCode()).isEqualTo(200);
		return session;
	}

	private List<String> titlesOf(Session reader, String category) throws Exception {
		List<String> titles = new ArrayList<>();
		json(reader.send("GET", "/me/notifications?size=50&category=" + category, null)).path("content")
			.forEach(item -> titles.add(item.path("title").asString()));
		return titles;
	}

	private HttpResponse<String> openNotice(Session reader, String title) throws Exception {
		for (JsonNode item : json(reader.send("GET", "/me/notifications?size=50", null)).path("content")) {
			if (item.path("title").asString().equals(title)) {
				return reader.send("GET", "/me/notifications/" + item.path("id").asString(), null);
			}
		}
		throw new AssertionError("No notice titled " + title);
	}

	private JsonNode json(HttpResponse<String> response) throws Exception {
		return jsonMapper.readTree(response.body());
	}

	private final class Session {

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder builder = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1" + path));
			if (body != null) {
				builder.header("Content-Type", "application/json");
				builder.method(method, HttpRequest.BodyPublishers.ofString(body));
			}
			else {
				builder.method(method, HttpRequest.BodyPublishers.noBody());
			}
			String xsrf = xsrfToken();
			if (xsrf != null && !"GET".equals(method)) {
				builder.header("X-XSRF-TOKEN", xsrf);
			}
			return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		}

		private String xsrfToken() {
			return cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
				.map(HttpCookie::getValue)
				.findFirst()
				.orElse(null);
		}

	}

}
