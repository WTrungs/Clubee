package com.clubee.server.modules.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class FinanceFlowIT {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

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
	private TransactionTemplate transactionTemplate;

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
		assertThat(json(outsider.send("GET", "/me/report-periods?clubId=" + clubId, null)).path("code").asString())
			.isEqualTo("NOT_A_MEMBER");
		assertThat(json(member.send("GET", "/me/report-periods?clubId=" + clubId, null)).path("months").size())
			.isEqualTo(12);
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
			""".formatted(fundId, LocalDate.now(ClockConfig.ZONE), receiptId));
		assertThat(reused.statusCode()).isEqualTo(400);
		assertThat(json(treasurer.send("POST", base + "/funds/" + fundId + "/transitions",
			"{\"action\": \"SETTLE\", \"version\": 0}")).path("code").asString()).isEqualTo("INVALID_TRANSITION");
		assertThat(json(member.send("POST", base + "/funds/" + fundId + "/transitions",
			"{\"action\": \"SETTLE\", \"version\": 0}")).path("code").asString()).isEqualTo("FORBIDDEN");
	}

	@Test
	void duesCampaignCollectsIntoGeneralFund() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("dues-president-" + marker + "@example.com");
		Session treasurer = signUp("dues-treasurer-" + marker + "@example.com");
		Session member = signUp("dues-member-" + marker + "@example.com");
		HttpResponse<String> created = president.send("POST", "/clubs", """
			{"name": "CLB Đóng Quỹ %s", "shortName": "DQ", "field": "Học thuật", "description": "Câu lạc bộ thử đóng quỹ."}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String clubId = json(created).path("id").asString();
		UUID club = UUID.fromString(clubId);
		join(club, treasurer, PositionRole.TREASURER, ScopeType.CLUB, club);
		join(club, member, null, null, null);
		String base = "/clubs/" + clubId;
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		String memberId = accountRepository.findByEmailIgnoreCase(member.email).orElseThrow().getId().toString();
		String presidentId = accountRepository.findByEmailIgnoreCase(president.email).orElseThrow().getId().toString();
		String open = """
			{"name": "Học kỳ 1", "amount": 50000, "dueOn": "%s",
			 "exemptions": [{"userId": "%s", "kind": "REDUCED", "amount": 30000, "reason": "Hoàn cảnh khó khăn"}]}
			""".formatted(today.plusDays(7), memberId);

		assertThat(json(member.send("GET", base + "/dues-campaigns", null)).path("code").asString())
			.isEqualTo("FORBIDDEN");
		assertThat(president.send("POST", base + "/dues-campaigns", open).statusCode()).isEqualTo(403);
		assertThat(json(treasurer.send("GET", base + "/dues-candidates?q=tran", null)).size()).isEqualTo(3);
		HttpResponse<String> opened = treasurer.send("POST", base + "/dues-campaigns", open);
		assertThat(opened.statusCode()).isEqualTo(201);
		JsonNode campaign = json(opened);
		assertThat(campaign.path("memberCount").asInt()).isEqualTo(3);
		assertThat(campaign.path("expectedAmount").asLong()).isEqualTo(130_000);
		assertThat(campaign.path("allowedActions").toString()).contains("EDIT_AMOUNT");
		String items = base + "/dues-campaigns/" + campaign.path("id").asString() + "/items";

		JsonNode memberItem = itemOf(json(treasurer.send("GET", items, null)), memberId);
		assertThat(memberItem.path("exemption").path("kind").asString()).isEqualTo("REDUCED");
		String payment = "{\"amount\": 30000, \"paidOn\": \"%s\", \"version\": %d}".formatted(today,
			memberItem.path("version").asLong());
		HttpResponse<String> paid = treasurer.send("POST", items + "/" + memberItem.path("id").asString() + "/payments",
			payment);
		assertThat(paid.statusCode()).isEqualTo(201);
		assertThat(json(paid).path("status").asString()).isEqualTo("PAID");
		assertThat(json(treasurer.send("POST", items + "/" + memberItem.path("id").asString() + "/payments", payment))
			.path("code").asString()).isEqualTo("VERSION_CONFLICT");

		String campaignPath = base + "/dues-campaigns/" + campaign.path("id").asString();
		JsonNode detail = json(treasurer.send("GET", campaignPath, null));
		assertThat(detail.path("hasPayments").asBoolean()).isTrue();
		assertThat(detail.path("collectedAmount").asLong()).isEqualTo(30_000);
		assertThat(json(treasurer.send("PATCH", campaignPath,
			"{\"amount\": 60000, \"version\": %d}".formatted(detail.path("version").asLong())))
			.path("code").asString()).isEqualTo("HAS_PAYMENTS");
		assertThat(json(treasurer.send("GET", base + "/funds", null)).path("content").get(0).path("balance").asLong())
			.isEqualTo(30_000);
		assertThat(json(member.send("GET", base + "/transactions?category=MEMBER_DUES", null))
			.path("totalElements").asInt()).isEqualTo(1);

		JsonNode mine = json(member.send("GET", "/me/dues", null));
		assertThat(mine.size()).isEqualTo(1);
		assertThat(mine.get(0).path("status").asString()).isEqualTo("PAID");
		assertThat(mine.get(0).path("campaign").path("clubName").asString()).startsWith("CLB Đóng Quỹ");
		assertThat(mine.get(0).path("payments").get(0).path("amount").asLong()).isEqualTo(30_000);

		JsonNode closed = json(treasurer.send("POST", campaignPath + "/closure",
			"{\"version\": %d}".formatted(detail.path("version").asLong())));
		assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
		assertThat(closed.path("allowedActions").size()).isZero();
		JsonNode presidentItem = itemOf(json(treasurer.send("GET", items + "?status=UNPAID", null)), presidentId);
		assertThat(json(treasurer.send("POST", items + "/" + presidentItem.path("id").asString() + "/payments",
			"{\"amount\": 1000, \"paidOn\": \"%s\", \"version\": %d}".formatted(today,
				presidentItem.path("version").asLong()))).path("code").asString()).isEqualTo("CAMPAIGN_CLOSED");
		assertThat(json(president.send("GET", base + "/dues-campaigns?status=CLOSED", null)).path("totalElements")
			.asInt()).isEqualTo(1);
		assertThat(president.send("GET", base + "/dues-campaigns?status=NOPE", null).statusCode()).isEqualTo(400);
		JsonNode unpaid = json(president.send("GET", base + "/finance-report/unpaid-dues", null));
		assertThat(unpaid.path("totalElements").asInt()).isEqualTo(2);
		assertThat(unpaid.path("content").get(0).path("owed").asLong()).isEqualTo(50_000);
		assertThat(json(president.send("GET", base + "/finance-report?period=MONTH&key=" + today.toString()
			.substring(0, 7), null)).path("unpaidDuesCount").asInt()).isEqualTo(2);

		String export = base + "/finance-report/export?period=MONTH&key=" + today.toString().substring(0, 7)
			+ "&format=";
		HttpResponse<String> badFormat = president.send("GET", export + "csv", null);
		assertThat(badFormat.statusCode()).isEqualTo(400);
		assertThat(json(badFormat).path("errors").get(0).path("field").asString()).isEqualTo("format");
		HttpResponse<byte[]> xlsx = president.download(export + "xlsx");
		assertThat(xlsx.statusCode()).isEqualTo(200);
		assertThat(xlsx.headers().firstValue("Content-Disposition").orElseThrow()).contains("bao-cao-thu-chi-clb-");
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx.body()))) {
			assertThat(workbook.getNumberOfSheets()).isEqualTo(6);
			assertThat(workbook.getSheet("Chưa nộp quỹ").getLastRowNum()).isEqualTo(5);
		}
		JsonNode logged = json(president.send("GET", base + "/audit-logs?objectType=CLUB", null)).path("content").get(0);
		assertThat(logged.path("action").asString()).isEqualTo("EXPORT_REPORT");
		assertThat(logged.path("after").path("report").asString()).isEqualTo("Báo cáo thu chi");
		assertThat(logged.path("after").path("rows").asInt()).isEqualTo(2);
		assertThat(treasurer.download(export + "pdf").statusCode()).isEqualTo(200);
		assertThat(member.download(export + "pdf").statusCode()).isEqualTo(403);
	}

	@Test
	void advanceIsDisbursedSettledAndRefunded() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("adv-president-" + marker + "@example.com");
		Session treasurer = signUp("adv-treasurer-" + marker + "@example.com");
		Session lead = signUp("adv-lead-" + marker + "@example.com");
		Session member = signUp("adv-member-" + marker + "@example.com");
		HttpResponse<String> created = president.send("POST", "/clubs", """
			{"name": "CLB Tạm Ứng %s", "shortName": "TU", "field": "Học thuật", "description": "Câu lạc bộ thử tạm ứng."}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String clubId = json(created).path("id").asString();
		UUID club = UUID.fromString(clubId);
		join(club, treasurer, PositionRole.TREASURER, ScopeType.CLUB, club);
		join(club, lead, PositionRole.DEPARTMENT_HEAD, ScopeType.DEPARTMENT, UUID.randomUUID());
		join(club, member, null, null, null);
		String base = "/clubs/" + clubId;
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		String fundId = json(member.send("GET", base + "/funds", null)).path("content").get(0).path("id").asString();
		assertThat(json(treasurer.send("POST", base + "/transactions", income(fundId, 300_000))).path("status")
			.asString()).isEqualTo("POSTED");
		String propose = """
			{"fundId": "%s", "amount": %d, "purpose": "Mua loa cho đêm nhạc", "category": "EQUIPMENT", "settleBy": "%s"}
			""";

		assertThat(member.send("POST", base + "/advances", propose.formatted(fundId, 200_000, today.plusDays(14)))
			.statusCode()).isEqualTo(403);
		HttpResponse<String> proposed = lead.send("POST", base + "/advances",
			propose.formatted(fundId, 200_000, today.plusDays(14)));
		assertThat(proposed.statusCode()).isEqualTo(201);
		String advance = base + "/advances/" + json(proposed).path("id").asString();
		assertThat(member.send("GET", advance, null).statusCode()).isEqualTo(403);
		assertThat(json(member.send("GET", base + "/advances", null)).path("totalElements").asInt()).isZero();
		JsonNode presidentFund = json(president.send("GET", base + "/funds/" + fundId, null));
		assertThat(presidentFund.path("actionCounts").path("advances").asInt()).isEqualTo(1);
		assertThat(presidentFund.path("openAdvanceCount").asLong()).isEqualTo(1);

		assertThat(json(lead.send("POST", advance + "/transitions", transition("APPROVE", 0))).path("code").asString())
			.isEqualTo("FORBIDDEN");
		JsonNode approved = json(president.send("POST", advance + "/transitions", transition("APPROVE", 0)));
		assertThat(approved.path("status").asString()).isEqualTo("APPROVED");
		JsonNode disbursed = json(treasurer.send("POST", advance + "/transitions",
			transition("DISBURSE", approved.path("version").asLong())));
		assertThat(disbursed.path("status").asString()).isEqualTo("DISBURSED");
		assertThat(disbursed.path("disbursementTxId").asString()).isNotBlank();

		HttpResponse<String> second = lead.send("POST", base + "/advances",
			propose.formatted(fundId, 150_000, today.plusDays(7)));
		String secondPath = base + "/advances/" + json(second).path("id").asString();
		JsonNode secondApproved = json(president.send("POST", secondPath + "/transitions", transition("APPROVE", 0)));
		JsonNode shortfall = json(treasurer.send("POST", secondPath + "/transitions",
			transition("DISBURSE", secondApproved.path("version").asLong())));
		assertThat(shortfall.path("code").asString()).isEqualTo("INSUFFICIENT_BALANCE");
		assertThat(shortfall.path("detail").asString()).contains("100.000");

		HttpResponse<String> uploaded = lead.upload(base + "/transaction-attachments", "hoa-don-loa.pdf",
			"%PDF-1.7 hoa don loa".getBytes(StandardCharsets.UTF_8));
		assertThat(uploaded.statusCode()).isEqualTo(201);
		HttpResponse<String> submitted = lead.send("POST", advance + "/settlement-lines", """
			{"amount": 150000, "description": "Mua loa", "spentOn": "%s", "attachmentIds": ["%s"], "version": %d}
			""".formatted(today, json(uploaded).path("id").asString(), disbursed.path("version").asLong()));
		assertThat(submitted.statusCode()).isEqualTo(201);
		JsonNode withLine = json(submitted);
		assertThat(withLine.path("lines").get(0).path("attachments").size()).isEqualTo(1);
		assertThat(withLine.path("allowedActions").toString()).contains("SUBMIT_SETTLEMENT");
		JsonNode confirmed = json(treasurer.send("POST", advance + "/settlement-lines/"
			+ withLine.path("lines").get(0).path("id").asString() + "/decision",
			"{\"action\": \"CONFIRM\", \"version\": %d}".formatted(withLine.path("version").asLong())));
		assertThat(confirmed.path("status").asString()).isEqualTo("PARTIALLY_SETTLED");
		assertThat(confirmed.path("confirmedAmount").asLong()).isEqualTo(150_000);
		JsonNode closed = json(treasurer.send("POST", advance + "/closure",
			"{\"version\": %d}".formatted(confirmed.path("version").asLong())));
		assertThat(closed.path("status").asString()).isEqualTo("SETTLED");
		assertThat(closed.path("closure").path("kind").asString()).isEqualTo("REFUND");
		assertThat(closed.path("closure").path("amount").asLong()).isEqualTo(50_000);
		assertThat(json(treasurer.send("GET", base + "/funds/" + fundId, null)).path("balance").asLong())
			.isEqualTo(150_000);
		assertThat(json(lead.send("GET", base + "/advances?mine=true", null)).path("totalElements").asInt())
			.isEqualTo(2);

		assertThat(json(lead.send("POST", base + "/transactions", expense(fundId, 40_000))).path("status")
			.asString()).isEqualTo("PROPOSED");
		assertThat(json(member.send("GET", base + "/finance-report/periods", null)).path("code").asString())
			.isEqualTo("FORBIDDEN");
		JsonNode periods = json(president.send("GET", base + "/finance-report/periods", null));
		assertThat(periods.path("months").size()).isEqualTo(12);
		JsonNode report = json(president.send("GET", base + "/finance-report?period=CUSTOM&from=%s&to=%s"
			.formatted(today.minusDays(1), today), null));
		assertThat(report.path("totalIncome").asLong()).isEqualTo(350_000);
		assertThat(report.path("totalExpense").asLong()).isEqualTo(200_000);
		assertThat(report.path("net").asLong()).isEqualTo(150_000);
		assertThat(report.path("flagged").size()).isZero();
		assertThat(president.send("GET", base + "/finance-report?period=CUSTOM&from=%s&to=%s&eventId=x"
			.formatted(today, today), null).statusCode()).isEqualTo(400);
	}

	@Test
	void eventFundIsSeenByItsCrewAndSharedWithTheCoHostWhenCancelled() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("ef-president-" + marker + "@example.com");
		Session treasurer = signUp("ef-treasurer-" + marker + "@example.com");
		Session lead = signUp("ef-lead-" + marker + "@example.com");
		Session member = signUp("ef-member-" + marker + "@example.com");
		Session partner = signUp("ef-partner-" + marker + "@example.com");
		String clubId = createClub(president, "CLB Chủ trì " + marker);
		String partnerClubId = createClub(partner, "CLB Bạn " + marker);
		UUID club = UUID.fromString(clubId);
		join(club, treasurer, PositionRole.TREASURER, ScopeType.CLUB, club);
		join(club, lead, null, null, null);
		join(club, member, null, null, null);
		String base = "/clubs/" + clubId;
		Instant startAt = Instant.now().plus(Duration.ofDays(6)).truncatedTo(ChronoUnit.SECONDS);
		JsonNode event = json(president.send("POST", base + "/events", """
			{"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s",
			 "format": "OFFLINE", "location": "Hội trường lớn", "capacity": 50, "leadUserId": "%s"}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3)),
			accountRepository.findByEmailIgnoreCase(lead.email).orElseThrow().getId())));
		String eventPath = base + "/events/" + event.path("id").asString();
		String fundId = event.path("fundId").asString();
		String fund = base + "/funds/" + fundId;
		assertThat(json(treasurer.send("POST", base + "/transactions", income(fundId, 400_000))).path("status")
			.asString()).isEqualTo("POSTED");
		JsonNode proposal = json(lead.send("POST", base + "/transactions", expense(fundId, 100_000)));
		assertThat(proposal.path("status").asString()).isEqualTo("PROPOSED");

		assertThat(json(member.send("GET", base + "/funds", null)).path("totalElements").asInt()).isEqualTo(1);
		assertThat(member.send("GET", fund, null).statusCode()).isEqualTo(403);
		assertThat(json(member.send("GET", base + "/transactions", null)).path("totalElements").asInt()).isZero();
		assertThat(member.send("GET", base + "/transactions/" + proposal.path("id").asString(), null).statusCode())
			.isEqualTo(403);
		assertThat(json(member.send("POST", base + "/transactions", expense(fundId, 10_000))).path("code").asString())
			.isEqualTo("FORBIDDEN");
		assertThat(json(lead.send("GET", base + "/funds", null)).path("totalElements").asInt()).isEqualTo(2);
		assertThat(json(lead.send("GET", base + "/transactions", null)).path("totalElements").asInt()).isEqualTo(2);
		assertThat(json(lead.send("GET", fund, null)).path("allowedActions").toString()).contains("PROPOSE_EXPENSE");

		assertThat(partner.send("GET", base + "/funds", null).statusCode()).isEqualTo(403);
		assertThat(president.send("POST", eventPath + "/co-hosts", """
			{"clubId": "%s", "message": ""}
			""".formatted(partnerClubId)).statusCode()).isEqualTo(201);
		JsonNode invitation = json(partner.send("GET", "/clubs/" + partnerClubId + "/co-host-invitations", null))
			.get(0);
		assertThat(partner.send("POST", "/clubs/" + partnerClubId + "/co-host-invitations/"
			+ invitation.path("id").asString() + "/decision", """
			{"decision": "ACCEPT", "note": "", "version": %d}
			""".formatted(invitation.path("version").asLong())).statusCode()).isEqualTo(200);
		JsonNode partnerFunds = json(partner.send("GET", base + "/funds", null)).path("content");
		assertThat(partnerFunds.size()).isEqualTo(1);
		assertThat(partnerFunds.get(0).path("id").asString()).isEqualTo(fundId);
		String generalId = json(member.send("GET", base + "/funds", null)).path("content").get(0).path("id").asString();
		for (String path : List.of("/funds/" + generalId, "/transactions?fundId=" + generalId)) {
			assertThat(json(partner.send("GET", base + path, null)).path("detail").asString())
				.isEqualTo("Chỉ thành viên CLB xem được Quỹ chung.");
		}
		assertThat(json(partner.send("GET", base + "/transactions", null)).path("totalElements").asInt()).isEqualTo(1);

		JsonNode approved = json(president.send("POST", base + "/transactions/" + proposal.path("id").asString()
			+ "/transitions", transition("APPROVE", 0)));
		assertThat(treasurer.send("POST", base + "/transactions/" + proposal.path("id").asString() + "/transitions",
			post(approved.path("version").asLong(), 100_000, "[]")).statusCode()).isEqualTo(200);
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		JsonNode report = json(president.send("GET", base + "/finance-report?period=CUSTOM&from=%s&to=%s&eventId=%s"
			.formatted(today, today, event.path("id").asString()), null));
		assertThat(report.path("event").path("name").asString()).isEqualTo("Đêm nhạc");
		assertThat(report.path("totalIncome").asLong()).isEqualTo(400_000);
		assertThat(report.path("totalExpense").asLong()).isEqualTo(100_000);

		assertThat(json(settle(treasurer, fund, "[]")).path("code").asString()).isEqualTo("INVALID_TRANSITION");
		long version = json(president.send("GET", eventPath, null)).path("version").asLong();
		assertThat(president.send("POST", eventPath + "/transitions", """
			{"action": "CANCEL", "version": %d, "reason": "Hội trường sửa chữa"}
			""".formatted(version)).statusCode()).isEqualTo(200);
		JsonNode cancelled = json(treasurer.send("GET", fund, null));
		assertThat(cancelled.path("refundOnly").asBoolean()).isTrue();
		assertThat(cancelled.path("event").path("status").asString()).isEqualTo("CANCELLED");
		assertThat(cancelled.path("coHosts").get(0).path("name").asString()).isEqualTo("CLB Bạn " + marker);
		assertThat(partner.send("GET", fund, null).statusCode()).isEqualTo(403);
		assertThat(json(president.send("POST", base + "/transactions", expense(fundId, 20_000))).path("code")
			.asString()).isEqualTo("EVENT_CANCELLED");
		assertThat(json(president.send("POST", base + "/advances", """
			{"fundId": "%s", "amount": 20000, "purpose": "Mua nước uống", "category": "FOOD", "settleBy": "%s"}
			""".formatted(fundId, today.plusDays(7)))).path("code").asString()).isEqualTo("EVENT_CANCELLED");

		String share = "[{\"clubId\": \"%s\", \"amount\": %d, \"note\": \"Công hậu cần\"}]";
		HttpResponse<String> stranger = settle(treasurer, fund, share.formatted(clubId, 1_000));
		assertThat(stranger.statusCode()).isEqualTo(400);
		assertThat(json(stranger).path("errors").get(0).path("field").asString()).isEqualTo("shares[0].clubId");
		assertThat(json(settle(treasurer, fund, share.formatted(partnerClubId, 300_001))).path("code").asString())
			.isEqualTo("SHARE_EXCEEDS_BALANCE");
		JsonNode settled = json(settle(treasurer, fund, share.formatted(partnerClubId, 120_000)));
		assertThat(settled.path("status").asString()).isEqualTo("SETTLED");
		assertThat(settled.path("balance").asLong()).isZero();
		JsonNode ledger = json(president.send("GET", base + "/transactions?fundId=" + fundId, null)).path("content");
		assertThat(ledger.toString()).contains("CO_HOST_SHARE", "Chia cho CLB Bạn " + marker, "TRANSFER");
		JsonNode seenByMember = json(member.send("GET", base + "/transactions", null)).path("content");
		assertThat(seenByMember.size()).isEqualTo(1);
		assertThat(seenByMember.get(0).path("type").asString()).isEqualTo("TRANSFER");
		assertThat(seenByMember.get(0).path("amount").asLong()).isEqualTo(180_000);
		for (JsonNode row : ledger) {
			boolean transfer = row.path("type").asString().equals("TRANSFER");
			assertThat(member.send("GET", base + "/transactions/" + row.path("id").asString(), null).statusCode())
				.isEqualTo(transfer ? 200 : 403);
		}
		assertThat(json(president.send("GET", base + "/funds", null)).path("content").get(0).path("balance").asLong())
			.isEqualTo(180_000);
		JsonNode notice = json(partner.send("GET", "/me/notifications?category=FINANCE", null)).path("content").get(0);
		assertThat(notice.path("title").asString()).isEqualTo("CLB Chủ trì " + marker
			+ " chia 120.000 đ cho CLB bạn khi quyết toán Đêm nhạc");
	}

	@Test
	void settlementWaitsForTheIncomeBeingRecordedAndMovesItToo() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("race-president-" + marker + "@example.com");
		Session treasurer = signUp("race-treasurer-" + marker + "@example.com");
		String clubId = createClub(president, "CLB Song song " + marker);
		UUID club = UUID.fromString(clubId);
		join(club, treasurer, PositionRole.TREASURER, ScopeType.CLUB, club);
		String base = "/clubs/" + clubId;
		Instant startAt = Instant.now().plus(Duration.ofDays(6)).truncatedTo(ChronoUnit.SECONDS);
		JsonNode event = json(president.send("POST", base + "/events", """
			{"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s",
			 "format": "OFFLINE", "location": "Hội trường lớn", "capacity": 50}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3)))));
		String fundId = event.path("fundId").asString();
		String fund = base + "/funds/" + fundId;
		assertThat(treasurer.send("POST", base + "/transactions", income(fundId, 100_000)).statusCode())
			.isEqualTo(201);
		jdbcTemplate.update("""
			UPDATE club_event SET start_at = now() - interval '3 hours', end_at = now() - interval '1 hour' WHERE id = ?
			""", UUID.fromString(event.path("id").asString()));

		CompletableFuture<HttpResponse<String>> settling = transactionTemplate.execute(status -> {
			jdbcTemplate.queryForList("SELECT id FROM fund WHERE id = ? FOR UPDATE", UUID.fromString(fundId));
			jdbcTemplate.update("""
				INSERT INTO fin_transaction (id, club_id, fund_id, type, direction, amount, category, description,
					search_text, occurred_on, status, proposer_id, posted_at, sort_date, sort_at, created_at, updated_at,
					version)
				SELECT gen_random_uuid(), club_id, fund_id, type, direction, 50000, category, description, search_text,
					occurred_on, status, proposer_id, posted_at, sort_date, sort_at, created_at, updated_at, version
				FROM fin_transaction WHERE fund_id = ?
				""", UUID.fromString(fundId));
			CompletableFuture<HttpResponse<String>> request = CompletableFuture.supplyAsync(() -> {
				try {
					return settle(treasurer, fund, "[]");
				}
				catch (Exception ex) {
					throw new IllegalStateException(ex);
				}
			});
			assertThatThrownBy(() -> request.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
			return request;
		});
		HttpResponse<String> settled = settling.get(20, TimeUnit.SECONDS);
		assertThat(settled.statusCode()).as(settled.body()).isEqualTo(200);
		assertThat(json(settled).path("balance").asLong()).isZero();
		assertThat(json(president.send("GET", base + "/funds", null)).path("content").get(0).path("balance").asLong())
			.isEqualTo(150_000);
	}

	private String createClub(Session founder, String name) throws Exception {
		HttpResponse<String> created = founder.send("POST", "/clubs", """
			{"name": "%s", "shortName": "TC", "field": "Học thuật", "description": "Câu lạc bộ thử quỹ sự kiện."}
			""".formatted(name));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created).path("id").asString();
	}

	private HttpResponse<String> settle(Session actor, String fund, String shares) throws Exception {
		long version = json(actor.send("GET", fund, null)).path("version").asLong();
		return actor.send("POST", fund + "/transitions",
			"{\"action\": \"SETTLE\", \"version\": %d, \"shares\": %s}".formatted(version, shares));
	}

	private static JsonNode itemOf(JsonNode page, String accountId) {
		for (JsonNode item : page.path("content")) {
			if (item.path("member").path("id").asString().equals(accountId)) {
				return item;
			}
		}
		throw new AssertionError("Không thấy dòng của người này trong đợt đóng quỹ");
	}

	private void join(UUID clubId, Session session, PositionRole role, ScopeType scopeType, UUID scopeId) {
		Account account = accountRepository.findByEmailIgnoreCase(session.email).orElseThrow();
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		membershipRepository.saveAndFlush(Membership.founder(clubId, account.getId(), today));
		if (role != null) {
			positionRepository.saveAndFlush(com.clubee.server.modules.org.TestPositionFixtures.standing(fixtureJdbc, fixtureRoles, fixtureTerms, clubId, account.getId(), role,
				scopeType, scopeId, today));
		}
	}

	private static String income(String fundId, long amount) {
		return """
			{"fundId": "%s", "type": "INCOME", "amount": %d, "category": "SPONSORSHIP", "description": "Tài trợ",
			 "occurredOn": "%s", "attachmentIds": []}
			""".formatted(fundId, amount, LocalDate.now(ClockConfig.ZONE));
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
			{"fullName": "Trần Quỹ", "email": "%s", "password": "matkhau123", %s}
			""".formatted(email, StudentFixtures.fields(email));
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

		HttpResponse<byte[]> download(String path) throws Exception {
			return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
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
