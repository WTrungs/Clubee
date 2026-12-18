package com.clubee.server.modules.finance;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class FinanceFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private PositionAssignmentRepository positionRepository;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void incomeExpenseApprovalPostingAndBalance() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("president-" + marker + "@example.com");
		Session treasurer = signUp("treasurer-" + marker + "@example.com");
		Session lead = signUp("lead-" + marker + "@example.com");
		Session member = signUp("member-" + marker + "@example.com");
		Session outsider = signUp("outsider-" + marker + "@example.com");
		HttpResponse<String> created = president.send("POST", "/clubs", """
			{"name": "CLB Tài Chính %s", "shortName": "TC", "field": "Học thuật", "description": "Câu lạc bộ thử quỹ."}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String clubId = json(created).path("id").asString();
		UUID club = UUID.fromString(clubId);
		join(club, treasurer, PositionRole.TREASURER, ScopeType.CLUB, club);
		join(club, lead, PositionRole.DEPARTMENT_HEAD, ScopeType.DEPARTMENT, UUID.randomUUID());
		join(club, member, null, null, null);
		String base = "/clubs/" + clubId;

		assertThat(json(outsider.send("GET", base + "/funds", null)).path("code").asString())
			.isEqualTo("NOT_A_MEMBER");
		JsonNode funds = json(member.send("GET", base + "/funds", null));
		assertThat(funds.path("totalElements").asInt()).isEqualTo(1);
		String fundId = funds.path("content").get(0).path("id").asString();
		assertThat(funds.path("content").get(0).path("kind").asString()).isEqualTo("GENERAL");
		JsonNode treasurerView = json(treasurer.send("GET", base + "/funds/" + fundId, null));
		assertThat(treasurerView.path("allowedActions").toString()).contains("RECORD_INCOME");
		assertThat(treasurerView.path("receiptThreshold").asLong()).isEqualTo(200_000);

		HttpResponse<String> forbiddenIncome = member.send("POST", base + "/transactions", income(fundId, 500_000));
		assertThat(forbiddenIncome.statusCode()).isEqualTo(403);
		JsonNode incomeTx = json(treasurer.send("POST", base + "/transactions", income(fundId, 500_000)));
		assertThat(incomeTx.path("status").asString()).isEqualTo("POSTED");

		JsonNode proposal = json(lead.send("POST", base + "/transactions", expense(fundId, 300_000)));
		assertThat(proposal.path("status").asString()).isEqualTo("PROPOSED");
		String proposalId = proposal.path("id").asString();
		assertThat(json(member.send("GET", base + "/transactions", null)).path("totalElements").asInt())
			.isEqualTo(1);
		assertThat(member.send("GET", base + "/transactions/" + proposalId, null).statusCode()).isEqualTo(403);
		assertThat(json(president.send("GET", base + "/transactions?q=TAI%20TRO", null)).path("totalElements").asInt())
			.isEqualTo(1);
		assertThat(json(president.send("GET", base + "/transactions?q=tran%20quy", null)).path("totalElements")
			.asInt()).isEqualTo(2);
		assertThat(json(president.send("GET", base + "/transactions?q=khong%20co", null)).path("totalElements")
			.asInt()).isZero();
		assertThat(json(president.send("GET", base + "/transactions?status=PROPOSED", null)).path("content").get(0)
			.path("actionRequired").asBoolean()).isTrue();

		assertThat(json(lead.send("POST", base + "/transactions/" + proposalId + "/transitions",
			transition("APPROVE", 0))).path("code").asString()).isEqualTo("FORBIDDEN");
		JsonNode approved = json(president.send("POST", base + "/transactions/" + proposalId + "/transitions",
			transition("APPROVE", 0)));
		assertThat(approved.path("status").asString()).isEqualTo("APPROVED");
		long approvedVersion = approved.path("version").asLong();

		HttpResponse<String> withoutReceipt = treasurer.send("POST", base + "/transactions/" + proposalId
			+ "/transitions", post(approvedVersion, 350_000, "[]"));
		assertThat(withoutReceipt.statusCode()).isEqualTo(400);
		assertThat(json(withoutReceipt).path("errors").get(0).path("field").asString()).isEqualTo("receiptIds");

		HttpResponse<String> uploaded = treasurer.upload(base + "/transaction-attachments", "hoa-don.pdf",
			"%PDF-1.7 hoa don".getBytes(StandardCharsets.UTF_8));
		assertThat(uploaded.statusCode()).isEqualTo(201);
		String receiptId = json(uploaded).path("id").asString();
		JsonNode posted = json(treasurer.send("POST", base + "/transactions/" + proposalId + "/transitions",
			post(approvedVersion, 350_000, "[\"" + receiptId + "\"]")));
		assertThat(posted.path("status").asString()).isEqualTo("POSTED");
		assertThat(posted.path("amount").asLong()).isEqualTo(300_000);
		assertThat(posted.path("receipts").get(0).path("name").asString()).isEqualTo("hoa-don.pdf");
		assertThat(posted.path("supplements").get(0).path("amount").asLong()).isEqualTo(50_000);
		String supplementId = posted.path("supplements").get(0).path("id").asString();

		JsonNode supplement = json(president.send("POST", base + "/transactions/" + supplementId + "/transitions",
			transition("APPROVE", 0)));
		JsonNode supplementPosted = json(treasurer.send("POST", base + "/transactions/" + supplementId
			+ "/transitions", post(supplement.path("version").asLong(), 50_000, "[]")));
		assertThat(supplementPosted.path("status").asString()).isEqualTo("POSTED");
		assertThat(json(member.send("GET", base + "/funds/" + fundId, null)).path("balance").asLong())
			.isEqualTo(150_000);

		JsonNode big = json(lead.send("POST", base + "/transactions", expense(fundId, 180_000)));
		JsonNode bigApproved = json(president.send("POST", base + "/transactions/" + big.path("id").asString()
			+ "/transitions", transition("APPROVE", big.path("version").asLong())));
		HttpResponse<String> overdraw = treasurer.send("POST", base + "/transactions/" + big.path("id").asString()
			+ "/transitions", post(bigApproved.path("version").asLong(), 180_000, "[]"));
		assertThat(overdraw.statusCode()).isEqualTo(422);
		assertThat(json(overdraw).path("code").asString()).isEqualTo("INSUFFICIENT_FUNDS");
		assertThat(json(overdraw).path("detail").asString()).contains("150.000");

		HttpResponse<String> reused = treasurer.send("POST", base + "/transactions", """
			{"fundId": "%s", "type": "INCOME", "amount": 1000, "category": "OTHER_INCOME", "description": "Thu lẻ",
			 "occurredOn": "%s", "attachmentIds": ["%s"]}
			""".formatted(fundId, LocalDate.now(), receiptId));
		assertThat(reused.statusCode()).isEqualTo(400);
		assertThat(json(treasurer.send("POST", base + "/funds/" + fundId + "/transitions",
			"{\"action\": \"SETTLE\", \"version\": 0}")).path("code").asString()).isEqualTo("INVALID_TRANSITION");
		assertThat(json(member.send("POST", base + "/funds/" + fundId + "/transitions",
			"{\"action\": \"SETTLE\", \"version\": 0}")).path("code").asString()).isEqualTo("FORBIDDEN");
	}

	private void join(UUID clubId, Session session, PositionRole role, ScopeType scopeType, UUID scopeId) {
		Account account = accountRepository.findByEmailIgnoreCase(session.email).orElseThrow();
		LocalDate today = LocalDate.now();
		membershipRepository.saveAndFlush(Membership.founder(clubId, account.getId(), today));
		if (role != null) {
			positionRepository.saveAndFlush(PositionAssignment.scopedPosition(clubId, account.getId(), role,
				scopeType, scopeId, today, null, account.getId()));
		}
	}

	private static String income(String fundId, long amount) {
		return """
			{"fundId": "%s", "type": "INCOME", "amount": %d, "category": "SPONSORSHIP", "description": "Tài trợ",
			 "occurredOn": "%s", "attachmentIds": []}
			""".formatted(fundId, amount, LocalDate.now());
	}

	private static String expense(String fundId, long amount) {
		return """
			{"fundId": "%s", "type": "EXPENSE", "amount": %d, "category": "EQUIPMENT", "description": "Mua loa",
			 "attachmentIds": []}
			""".formatted(fundId, amount);
	}

	private static String transition(String action, long version) {
		return "{\"action\": \"%s\", \"version\": %d}".formatted(action, version);
	}

	private static String post(long version, long actualAmount, String receiptIds) {
		return """
			{"action": "POST", "version": %d, "actualAmount": %d, "receiptIds": %s}
			""".formatted(version, actualAmount, receiptIds);
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session(email);
		session.send("GET", "/me", null);
		String credentials = """
			{"fullName": "Trần Quỹ", "email": "%s", "password": "matkhau123"}
			""".formatted(email);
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

		private final String email;

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		Session(String email) {
			this.email = email;
		}

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder request = request(path).header("Content-Type", "application/json")
				.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body));
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<String> upload(String path, String fileName, byte[] content) throws Exception {
			String boundary = "finance-boundary";
			ByteArrayOutputStream body = new ByteArrayOutputStream();
			body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
				+ "\"\r\nContent-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8));
			body.write(content);
			body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
			HttpRequest.Builder request = request(path)
				.header("Content-Type", "multipart/form-data; boundary=" + boundary)
				.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

		private HttpRequest.Builder request(String path) {
			HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1"
				+ path));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(token -> request.header("X-XSRF-TOKEN", token));
			return request;
		}

	}

}
