package com.clubee.server.modules.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.event.service.EventReconfirmExpiryScheduler;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.TestPositionFixtures;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
class EventFlowIT {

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
	private ClubRoleRepository roleRepository;

	@Autowired
	private TermApi termApi;

	@Autowired
	private EventReconfirmExpiryScheduler reconfirmScheduler;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void eventLifecycleSubcommitteeStaffSignupAndPublicGuestPassFlow() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("evt-founder-" + marker + "@example.com");

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Sự kiện %s", "shortName": "SK", "field": "Văn nghệ", "description": "CLB văn nghệ sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		Instant startAt = Instant.now().plus(Duration.ofDays(5));
		Instant endAt = startAt.plus(Duration.ofHours(3));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/events", """
			{
				"name": "Đêm nhạc mùa thu %s",
				"description": "Chương trình âm nhạc mở cho khách",
				"startAt": "%s",
				"endAt": "%s",
				"format": "OFFLINE",
				"location": "Hội trường lớn",
				"capacity": 2,
				"openToGuests": true,
				"asDraft": false
			}
			""".formatted(marker, startAt, endAt));
		assertThat(created.statusCode()).isEqualTo(201);
		JsonNode eventJson = json(created);
		String eventId = eventJson.path("id").asString();
		assertThat(eventJson.path("status").asString()).isEqualTo("APPROVED");

		HttpResponse<String> opened = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/transitions", """
			{"action": "OPEN_REGISTRATION", "version": %d}
			""".formatted(eventJson.path("version").asLong()));
		assertThat(opened.statusCode()).isEqualTo(200);
		assertThat(json(opened).path("status").asString()).isEqualTo("REGISTRATION_OPEN");

		HttpResponse<String> sub = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/subcommittees", """
			{"name": "Tiểu ban Truyền thông", "description": "Phụ trách truyền thông", "quota": 5}
			""");
		assertThat(sub.statusCode()).isEqualTo(201);
		String subId = json(sub).path("id").asString();

		HttpResponse<String> signupOpen = founder.send("PUT", "/clubs/" + clubId + "/events/" + eventId + "/staff-signup", """
			{"open": true, "version": %d}
			""".formatted(json(opened).path("version").asLong()));
		assertThat(signupOpen.statusCode()).isEqualTo(200);

		HttpResponse<String> signedUp = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/staff-signups", """
			{"subcommitteeId": "%s", "note": ""}
			""".formatted(subId));
		assertThat(signedUp.statusCode()).isEqualTo(201);
		assertThat(json(signedUp).path("mySubcommitteeName").asString()).isEqualTo("Tiểu ban Truyền thông");

		HttpResponse<String> memberReg = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/registrations", null);
		assertThat(memberReg.statusCode()).isEqualTo(201);
		assertThat(json(memberReg).path("status").asString()).isEqualTo("CONFIRMED");

		Session guest = new Session();
		HttpResponse<String> pub = guest.send("GET", "/public/events/" + eventId, null);
		assertThat(pub.statusCode()).isEqualTo(200);
		assertThat(json(pub).path("registrationOpen").asBoolean()).isTrue();

		guest.send("GET", "/me", null);
		HttpResponse<String> guestReg = guest.send("POST", "/public/events/" + eventId + "/guest-registrations", """
			{"fullName": "Lê Khách Mời", "email": "guest-%s@example.com", "phone": "0912345678"}
			""".formatted(marker));
		assertThat(guestReg.statusCode()).isEqualTo(201);
		String code = json(guestReg).path("code").asString();
		assertThat(json(guestReg).path("status").asString()).isEqualTo("CONFIRMED");

		HttpResponse<String> pass = guest.send("GET", "/public/guest-passes/" + code, null);
		assertThat(pass.statusCode()).isEqualTo(200);
		assertThat(json(pass).path("emailHint").asString()).contains("***");

		HttpResponse<String> cancelledPass = guest.send("POST", "/public/guest-passes/" + code + "/cancellation", null);
		assertThat(cancelledPass.statusCode()).isEqualTo(200);
		assertThat(json(cancelledPass).path("status").asString()).isEqualTo("CANCELLED");

		HttpResponse<String> sub2 = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/subcommittees", """
			{"name": "Tiểu ban Hậu cần", "description": "Chuẩn bị thiết bị", "quota": 5}
			""");
		assertThat(sub2.statusCode()).isEqualTo(201);
		String sub2Id = json(sub2).path("id").asString();

		HttpResponse<String> secondJoin = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/staff-signups", """
			{"subcommitteeId": "%s", "note": ""}
			""".formatted(sub2Id));
		assertThat(secondJoin.statusCode()).isEqualTo(201);

		String ctvEmail = "ctv-" + marker + "@example.com";
		Session ctv = signUp(ctvEmail);
		HttpResponse<String> addedCtv = founder.send(
			"POST", "/clubs/" + clubId + "/events/" + eventId + "/subcommittees/" + sub2Id + "/collaborators", """
			{"email": "%s"}
			""".formatted(ctvEmail));
		assertThat(addedCtv.statusCode()).isEqualTo(200);

		HttpResponse<String> ctvViewEvent = ctv.send("GET", "/clubs/" + clubId + "/events/" + eventId, null);
		assertThat(ctvViewEvent.statusCode()).isEqualTo(200);
		HttpResponse<String> ctvCalendar = ctv.send(
			"GET", "/me/calendar?from=" + java.time.LocalDate.now().toString()
				+ "&to=" + java.time.LocalDate.now().plusDays(14).toString(), null);
		assertThat(ctvCalendar.statusCode()).isEqualTo(200);
		assertThat(json(ctvCalendar).path("items").toString()).contains(eventId);

		HttpResponse<String> detailBeforeCancel = founder.send("GET", "/clubs/" + clubId + "/events/" + eventId, null);
		long versionBeforeCancel = json(detailBeforeCancel).path("version").asLong();
		HttpResponse<String> cancelledEvent = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/transitions", """
			{"action": "CANCEL", "version": %d, "reason": "Hủy sự kiện do thời tiết xấu"}
			""".formatted(versionBeforeCancel));
		assertThat(cancelledEvent.statusCode()).isEqualTo(200);
		HttpResponse<String> regsAfterCancel = founder.send("GET", "/clubs/" + clubId + "/events/" + eventId + "/registrations", null);
		assertThat(regsAfterCancel.statusCode()).isEqualTo(200);
		assertThat(json(regsAfterCancel).path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
	}

	@Test
	void eventNoticesReachMembersGuestsAndCoHosts() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String guestEmail = "notice-guest-" + marker + "@example.com";
		Session founder = signUp("notice-founder-" + marker + "@example.com");
		Session an = signUp("notice-an-" + marker + "@example.com");
		Session binh = signUp("notice-binh-" + marker + "@example.com");
		Session partner = signUp("notice-partner-" + marker + "@example.com");
		String clubId = createClub(founder, "CLB Chủ trì " + marker);
		String partnerClubId = createClub(partner, "CLB Bạn " + marker);
		join(clubId, "notice-an-" + marker + "@example.com");
		join(clubId, "notice-binh-" + marker + "@example.com");
		Instant startAt = Instant.now().plus(Duration.ofDays(6)).truncatedTo(ChronoUnit.SECONDS);
		JsonNode event = json(founder.send("POST", "/clubs/" + clubId + "/events", """
			{
				"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s",
				"format": "OFFLINE", "location": "Hội trường lớn", "capacity": 2, "openToGuests": true
			}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3)))));
		String base = "/clubs/" + clubId + "/events/" + event.path("id").asString();
		assertThat(founder.send("POST", base + "/transitions", """
			{"action": "OPEN_REGISTRATION", "version": %d}
			""".formatted(event.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(json(founder.send("POST", base + "/registrations", null)).path("status").asString())
			.isEqualTo("CONFIRMED");
		JsonNode seatOfAn = json(an.send("POST", base + "/registrations", null));
		assertThat(seatOfAn.path("status").asString()).isEqualTo("CONFIRMED");
		assertThat(json(binh.send("POST", base + "/registrations", null)).path("status").asString())
			.isEqualTo("WAITLISTED");
		Session guest = new Session();
		guest.send("GET", "/me", null);
		assertThat(guest.send("POST", "/public/events/" + event.path("id").asString() + "/guest-registrations", """
			{"fullName": "Lê Khách Mời", "email": "%s", "phone": "0912345678"}
			""".formatted(guestEmail)).statusCode()).isEqualTo(201);

		assertThat(founder.send("POST", base + "/co-hosts", """
			{"clubId": "%s", "message": "Cùng làm đêm nhạc nhé"}
			""".formatted(partnerClubId)).statusCode()).isEqualTo(201);
		String invited = "CLB Chủ trì " + marker + " mời CLB đồng tổ chức Đêm nhạc";
		assertThat(titlesOf(partner)).containsExactly(invited);
		JsonNode opened = json(openNotice(partner, invited));
		assertThat(opened.path("body").asString()).isEqualTo("Cùng làm đêm nhạc nhé");
		assertThat(opened.path("target").path("type").asString()).isEqualTo("EVENT_SHARED");
		JsonNode invitation = json(partner.send("GET", "/clubs/" + partnerClubId + "/co-host-invitations", null))
			.get(0);
		assertThat(partner.send("POST", "/clubs/" + partnerClubId + "/co-host-invitations/"
			+ invitation.path("id").asString() + "/decision", """
			{"decision": "ACCEPT", "note": "", "version": %d}
			""".formatted(invitation.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(titlesOf(founder)).containsExactly("CLB Bạn " + marker + " nhận lời đồng tổ chức Đêm nhạc");

		Instant movedTo = startAt.plus(Duration.ofDays(1));
		long version = json(founder.send("GET", base, null)).path("version").asLong();
		JsonNode moved = json(founder.send("POST", base + "/reschedule", """
			{"startAt": "%s", "endAt": "%s", "registrationDeadline": null, "reason": "Trùng lịch thi", "version": %d}
			""".formatted(movedTo, movedTo.plus(Duration.ofHours(3)), version)));
		assertThat(moved.path("myRegistration").path("status").asString()).isEqualTo("CONFIRMED");
		assertThat(titlesOf(an)).containsExactly("Sự kiện dời thời gian: Đêm nhạc");
		assertThat(titlesOf(binh)).containsExactly("Sự kiện dời thời gian: Đêm nhạc");
		assertThat(titlesOf(founder)).hasSize(1);
		assertThat(json(openNotice(an, "Sự kiện dời thời gian: Đêm nhạc")).path("body").asString())
			.contains("Hãy xác nhận tham dự trước").endsWith("Lý do: Trùng lịch thi");
		assertThat(subjectsTo(guestEmail)).contains("Sự kiện Đêm nhạc đổi thời gian");

		assertThat(an.send("POST", base + "/registrations/" + seatOfAn.path("id").asString() + "/cancellation", null)
			.statusCode()).isEqualTo(200);
		assertThat(titlesOf(binh).getFirst()).isEqualTo("Bạn đã được nhận chỗ: Đêm nhạc");

		JsonNode beforeCancel = json(founder.send("GET", base, null));
		assertThat(founder.send("POST", base + "/transitions", """
			{"action": "CANCEL", "version": %d, "reason": "Hội trường sửa chữa"}
			""".formatted(beforeCancel.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(titlesOf(binh).getFirst()).isEqualTo("Sự kiện Đêm nhạc đã bị hủy");
		assertThat(titlesOf(an)).hasSize(1);
		assertThat(titlesOf(founder)).hasSize(1);
		assertThat(subjectsTo(guestEmail)).contains("Sự kiện Đêm nhạc đã bị hủy");
		assertThat(json(openNotice(binh, "Sự kiện Đêm nhạc đã bị hủy")).path("body").asString())
			.isEqualTo("Lý do: Hội trường sửa chữa");
	}

	@Test
	void staffNoticesFollowEachStepAndUnconfirmedSeatsAreReleasedOnce() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String anEmail = "staff-an-" + marker + "@example.com";
		String binhEmail = "staff-binh-" + marker + "@example.com";
		Session founder = signUp("staff-founder-" + marker + "@example.com");
		Session an = signUp(anEmail);
		Session binh = signUp(binhEmail);
		String clubId = createClub(founder, "CLB Nhân sự " + marker);
		join(clubId, anEmail);
		join(clubId, binhEmail);
		String anId = accountRepository.findByEmailIgnoreCase(anEmail).orElseThrow().getId().toString();
		String binhId = accountRepository.findByEmailIgnoreCase(binhEmail).orElseThrow().getId().toString();
		Instant startAt = Instant.now().plus(Duration.ofDays(6)).truncatedTo(ChronoUnit.SECONDS);
		JsonNode event = json(founder.send("POST", "/clubs/" + clubId + "/events", """
			{
				"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s",
				"format": "OFFLINE", "location": "Hội trường lớn", "capacity": 5
			}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3)))));
		String base = "/clubs/" + clubId + "/events/" + event.path("id").asString();

		String mediaId = subcommittee(founder, base, "Truyền thông", "\"" + anId + "\"");
		assertThat(titlesOf(an)).containsExactly("Bạn được chọn làm Trưởng tiểu ban Truyền thông của Đêm nhạc");
		String logisticsId = subcommittee(founder, base, "Hậu cần", "null");
		assertThat(founder.send("POST", base + "/subcommittees/" + logisticsId + "/members", """
			{"userId": "%s"}
			""".formatted(binhId)).statusCode()).isEqualTo(200);
		assertThat(titlesOf(binh)).containsExactly("Bạn được mời vào tiểu ban Hậu cần của Đêm nhạc");
		assertThat(founder.send("PUT", base + "/subcommittees/" + logisticsId + "/lead", """
			{"userId": "%s", "reason": ""}
			""".formatted(binhId)).statusCode()).isEqualTo(200);
		assertThat(titlesOf(binh).getFirst()).isEqualTo("Bạn được chọn làm Trưởng tiểu ban Hậu cần của Đêm nhạc");

		String techId = subcommittee(founder, base, "Kỹ thuật", "null");
		long version = json(founder.send("GET", base, null)).path("version").asLong();
		assertThat(founder.send("PUT", base + "/staff-signup", """
			{"open": true, "version": %d}
			""".formatted(version)).statusCode()).isEqualTo(200);
		assertThat(signUpForStaff(an, base, techId)).isEqualTo(201);
		assertThat(titlesOf(founder)).containsExactly("Nguyễn Sự Kiện tự đăng ký vào tiểu ban Kỹ thuật");
		assertThat(signUpForStaff(binh, base, techId)).isEqualTo(201);
		assertThat(titlesOf(founder).getFirst()).isEqualTo("Yêu cầu vào tiểu ban Kỹ thuật vượt chỉ tiêu");
		assertThat(founder.send("POST", base + "/staff-signup-requests/" + pendingRequestId(founder, base)
			+ "/approval", null).statusCode()).isEqualTo(200);
		assertThat(titlesOf(binh).getFirst()).isEqualTo("Trưởng BTC đã nhận bạn vào tiểu ban Kỹ thuật");
		assertThat(signUpForStaff(binh, base, mediaId)).isEqualTo(201);
		assertThat(founder.send("POST", base + "/staff-signup-requests/" + pendingRequestId(founder, base)
			+ "/rejection", """
			{"reason": "Tiểu ban đã đủ người"}
			""").statusCode()).isEqualTo(200);
		assertThat(titlesOf(binh).getFirst()).isEqualTo("Yêu cầu vào tiểu ban Truyền thông không được duyệt");

		version = json(founder.send("GET", base, null)).path("version").asLong();
		assertThat(founder.send("POST", base + "/transitions", """
			{"action": "OPEN_REGISTRATION", "version": %d}
			""".formatted(version)).statusCode()).isEqualTo(200);
		assertThat(an.send("POST", base + "/registrations", null).statusCode()).isEqualTo(201);
		version = json(founder.send("GET", base, null)).path("version").asLong();
		assertThat(founder.send("POST", base + "/reschedule", """
			{"startAt": "%s", "endAt": "%s", "registrationDeadline": null, "reason": "Trùng lịch thi", "version": %d}
			""".formatted(startAt.plus(Duration.ofDays(1)), startAt.plus(Duration.ofDays(1)).plus(Duration.ofHours(3)),
			version)).statusCode()).isEqualTo(200);
		assertThat(jdbcTemplate.update("""
			UPDATE event_registration SET reconfirm_deadline = now() - interval '1 minute'
			WHERE event_id = ? AND account_id = ?
			""", UUID.fromString(event.path("id").asString()), UUID.fromString(anId))).isEqualTo(1);
		reconfirmScheduler.expirePendingReconfirmations();
		reconfirmScheduler.expirePendingReconfirmations();
		assertThat(titlesOf(an)).filteredOn("Đăng ký đã bị hủy: Đêm nhạc"::equals).hasSize(1);
	}

	@Test
	void approvedEventClosesOnlyAfterItsFundIsSettledIntoTheGeneralFund() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String leadEmail = "fund-lead-" + marker + "@example.com";
		String treasurerEmail = "fund-treasurer-" + marker + "@example.com";
		Session founder = signUp("fund-founder-" + marker + "@example.com");
		Session lead = signUp(leadEmail);
		Session treasurer = signUp(treasurerEmail);
		String clubId = createClub(founder, "CLB Quỹ sự kiện " + marker);
		join(clubId, leadEmail);
		join(clubId, treasurerEmail);
		makeTreasurer(clubId, treasurerEmail);
		String club = "/clubs/" + clubId;
		Instant startAt = Instant.now().plus(Duration.ofDays(6)).truncatedTo(ChronoUnit.SECONDS);
		String proposal = """
			{
				"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s",
				"format": "OFFLINE", "location": "Hội trường lớn", "capacity": 5
			}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3)));
		JsonNode event = json(lead.send("POST", club + "/events", proposal));
		String base = club + "/events/" + event.path("id").asString();
		assertThat(event.path("status").asString()).isEqualTo("DRAFT");
		assertThat(event.path("fundId").isNull()).isTrue();
		event = eventStep(lead, base, "SUBMIT", "");
		assertThat(event.path("fundId").isNull()).isTrue();
		event = eventStep(founder, base, "APPROVE", "");
		assertThat(event.path("status").asString()).isEqualTo("APPROVED");
		assertThat(event.path("fundStatus").asString()).isEqualTo("OPEN");
		assertThat(event.path("openAdvanceCount").asInt()).isZero();
		assertThat(event.path("allowedActions").toString()).contains("VIEW_FUND");
		String fundId = event.path("fundId").asString();
		String fund = club + "/funds/" + fundId;

		JsonNode funds = json(founder.send("GET", club + "/funds", null)).path("content");
		assertThat(funds.size()).isEqualTo(2);
		String generalFund = club + "/funds/" + funds.get(0).path("id").asString();
		assertThat(funds.get(0).path("kind").asString()).isEqualTo("GENERAL");
		assertThat(funds.get(1).path("name").asString()).isEqualTo("Quỹ Đêm nhạc");
		assertThat(funds.get(1).path("event").path("status").asString()).isEqualTo("APPROVED");

		String today = LocalDate.now(ClockConfig.ZONE).toString();
		assertThat(treasurer.send("POST", club + "/transactions", """
			{"fundId": "%s", "type": "INCOME", "amount": 500000, "category": "SPONSORSHIP", "description": "Tài trợ",
			 "occurredOn": "%s", "attachmentIds": []}
			""".formatted(fundId, today)).statusCode()).isEqualTo(201);
		JsonNode expense = json(lead.send("POST", club + "/transactions", """
			{"fundId": "%s", "type": "EXPENSE", "amount": 150000, "category": "EQUIPMENT", "description": "Thuê loa",
			 "attachmentIds": []}
			""".formatted(fundId)));
		String expensePath = club + "/transactions/" + expense.path("id").asString() + "/transitions";
		JsonNode advance = json(lead.send("POST", club + "/advances", """
			{"fundId": "%s", "amount": 100000, "purpose": "Mua nước uống", "category": "FOOD", "settleBy": "%s"}
			""".formatted(fundId, LocalDate.now(ClockConfig.ZONE).plusDays(7))));
		assertThat(advance.path("status").asString()).isEqualTo("PROPOSED");
		jdbcTemplate.update("""
			UPDATE club_event SET start_at = now() - interval '3 hours', end_at = now() - interval '1 hour' WHERE id = ?
			""", UUID.fromString(event.path("id").asString()));

		JsonNode ended = json(founder.send("GET", base, null));
		assertThat(ended.path("openAdvanceCount").asInt()).isEqualTo(1);
		assertThat(ended.path("allowedActions").toString()).doesNotContain("CLOSE");
		assertThat(rejectedStep(founder, base, "CLOSE")).isEqualTo("EVENT_HAS_OPEN_ADVANCES");
		assertThat(rejectedStep(treasurer, fund, "SETTLE")).isEqualTo("FUND_HAS_OPEN_ADVANCES");
		assertThat(founder.send("POST", club + "/advances/" + advance.path("id").asString() + "/transitions", """
			{"action": "REJECT", "version": 0, "reason": "Đã có nước tài trợ"}
			""").statusCode()).isEqualTo(200);
		assertThat(rejectedStep(founder, base, "CLOSE")).isEqualTo("FUND_NOT_SETTLED");
		assertThat(rejectedStep(treasurer, fund, "SETTLE")).isEqualTo("FUND_HAS_PENDING");
		JsonNode approved = json(founder.send("POST", expensePath, "{\"action\": \"APPROVE\", \"version\": 0}"));
		assertThat(treasurer.send("POST", expensePath, """
			{"action": "POST", "version": %d, "actualAmount": 150000, "receiptIds": []}
			""".formatted(approved.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(json(founder.send("GET", fund, null)).path("balance").asLong()).isEqualTo(350_000);

		assertThat(rejectedStep(founder, fund, "SETTLE")).isEqualTo("FORBIDDEN");
		JsonNode settled = eventStep(treasurer, fund, "SETTLE", "");
		assertThat(settled.path("status").asString()).isEqualTo("SETTLED");
		assertThat(settled.path("balance").asLong()).isZero();
		assertThat(settled.path("settledBy").path("fullName").asString()).isEqualTo("Nguyễn Sự Kiện");
		assertThat(json(founder.send("GET", generalFund, null)).path("balance").asLong()).isEqualTo(350_000);
		JsonNode logged = json(founder.send("GET", club + "/audit-logs", null)).path("content").get(0);
		assertThat(logged.path("action").asString()).isEqualTo("CREATE_TRANSACTION");
		assertThat(logged.toString()).contains("chuyển số dư về Quỹ chung");
		assertThat(rejectedStep(treasurer, fund, "SETTLE")).isEqualTo("FUND_SETTLED");

		assertThat(json(founder.send("GET", base, null)).path("allowedActions").toString()).contains("CLOSE");
		JsonNode closed = eventStep(founder, base, "CLOSE", "");
		assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
		assertThat(closed.path("fundStatus").asString()).isEqualTo("SETTLED");
	}

	private JsonNode eventStep(Session actor, String resource, String action, String reason) throws Exception {
		HttpResponse<String> moved = step(actor, resource, action, reason);
		assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
		return json(moved);
	}

	private String rejectedStep(Session actor, String resource, String action) throws Exception {
		HttpResponse<String> rejected = step(actor, resource, action, "");
		assertThat(rejected.statusCode()).as(rejected.body()).isIn(403, 422);
		return json(rejected).path("code").asString();
	}

	private HttpResponse<String> step(Session actor, String resource, String action, String reason) throws Exception {
		long version = json(actor.send("GET", resource, null)).path("version").asLong();
		return actor.send("POST", resource + "/transitions", """
			{"action": "%s", "version": %d, "reason": "%s"}
			""".formatted(action, version, reason));
	}

	private void makeTreasurer(String clubId, String email) {
		UUID club = UUID.fromString(clubId);
		UUID accountId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
		positionRepository.saveAndFlush(TestPositionFixtures.standing(jdbcTemplate, roleRepository, termApi, club,
			accountId, PositionRole.TREASURER, ScopeType.CLUB, club, LocalDate.now(ClockConfig.ZONE)));
	}

	private String subcommittee(Session founder, String base, String name, String leadUserId) throws Exception {
		HttpResponse<String> created = founder.send("POST", base + "/subcommittees", """
			{"name": "%s", "description": "", "quota": 1, "leadUserId": %s}
			""".formatted(name, leadUserId));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created).path("id").asString();
	}

	private int signUpForStaff(Session member, String base, String subcommitteeId) throws Exception {
		return member.send("POST", base + "/staff-signups", """
			{"subcommitteeId": "%s", "note": "Em muốn tham gia"}
			""".formatted(subcommitteeId)).statusCode();
	}

	private String pendingRequestId(Session founder, String base) throws Exception {
		return json(founder.send("GET", base + "/staff-signup-requests", null)).get(0).path("id").asString();
	}

	private String createClub(Session founder, String name) throws Exception {
		HttpResponse<String> created = founder.send("POST", "/clubs", """
			{"name": "%s", "shortName": "SK", "field": "Văn nghệ", "description": "CLB văn nghệ sinh viên."}
			""".formatted(name));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created).path("id").asString();
	}

	private void join(String clubId, String email) {
		UUID accountId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
		membershipRepository.saveAndFlush(
			Membership.founder(UUID.fromString(clubId), accountId, LocalDate.now(ClockConfig.ZONE)));
	}

	private List<String> titlesOf(Session reader) throws Exception {
		List<String> titles = new ArrayList<>();
		json(reader.send("GET", "/me/notifications?size=50&category=EVENT", null)).path("content")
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

	private List<String> subjectsTo(String email) {
		return jdbcTemplate.queryForList("SELECT subject FROM mail_outbox WHERE recipient = ?", String.class, email);
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "Nguyễn Sự Kiện", "email": "%s", "password": "Password123", %s}
			""".formatted(email, StudentFixtures.fields(email)));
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
