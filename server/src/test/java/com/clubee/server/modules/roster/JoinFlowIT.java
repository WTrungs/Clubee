package com.clubee.server.modules.roster;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class JoinFlowIT extends RosterFlow {

	private static final String INTRODUCTION = "Mình muốn tập đệm hát cùng mọi người.";

	@Test
	void requestsWaitForTheBoardWithTheirPastMemberships() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session returning = person(club, "cu", "Vũ Người Cũ");
		Session newcomer = person(club, "moi", "Phạm Người Mới");
		Session plain = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		enrollFormer(club, returning, media, 90, 30, MembershipExit.RESIGNED, "Bận học kỳ cuối.");

		JsonNode receipt = expect(201, join(club, returning, INTRODUCTION, null));
		assertThat(receipt.path("status").asString()).isEqualTo("PENDING");
		expect(201, join(club, newcomer, "  " + INTRODUCTION + " ", null));
		JsonNode again = expect(409, join(club, newcomer, INTRODUCTION, null));
		assertThat(again.path("code").asString()).isEqualTo("ALREADY_MEMBER");
		assertThat(again.path("detail").asString()).contains("Chờ duyệt");
		assertThat(code(409, join(club, plain, INTRODUCTION, null))).isEqualTo("ALREADY_MEMBER");

		JsonNode waiting = expect(200, club.president().get(club.path("/join-requests")));
		assertThat(waiting.path("totalElements").asInt()).isEqualTo(2);
		JsonNode first = waiting.path("content").get(0);
		assertThat(first.path("applicant").path("fullName").asString()).isEqualTo("Vũ Người Cũ");
		assertThat(first.path("pastMemberships").get(0).path("reason").asString()).isEqualTo("Bận học kỳ cuối.");
		assertThat(first.path("invitedBy").isNull()).isTrue();
		assertThat(first.path("studentId").isNull()).isTrue();
		assertThat(first.path("actionRequired").asBoolean()).isTrue();
		assertThat(texts(first.path("allowedActions"))).containsExactly("APPROVE_PROBATION", "APPROVE_ACTIVE", "REJECT");
		JsonNode second = waiting.path("content").get(1);
		assertThat(second.path("introduction").asString()).isEqualTo(INTRODUCTION);
		assertThat(second.path("contact").path("email").asString()).isEqualTo(newcomer.email);
		assertThat(second.path("pastMemberships").size()).isZero();

		assertThat(code(403, plain.get(club.path("/join-requests")))).isEqualTo("FORBIDDEN");
		assertThat(code(403, newcomer.get(club.path("/join-requests")))).isEqualTo("NOT_A_MEMBER");
		assertThat(jdbc.queryForObject("""
			select count(*) from audit_log where club_id = ? and action = 'CHANGE_MEMBER_STATUS'
			""", Integer.class, club.uuid())).isEqualTo(2);
	}

	@Test
	void requestsAreCheckedInOrder() throws Exception {
		Club club = newClub();
		Session person = person(club, "moi", "Phạm Người Mới");

		assertThat(code(404, person.send("POST", "/clubs/" + UUID.randomUUID() + "/join-requests", body(INTRODUCTION, null))))
			.isEqualTo("CLUB_NOT_FOUND");
		assertThat(code(404, person.send("POST", "/clubs/sai-ma/join-requests", body(INTRODUCTION, null))))
			.isEqualTo("CLUB_NOT_FOUND");
		assertThat(code(422, join(club, person, "Ngắn", "ma-khong-co"))).isEqualTo("INVITATION_NOT_ACTIVE");
		JsonNode invalid = expect(400, join(club, person, "Ngắn", null));
		assertThat(invalid.path("errors").get(0).path("field").asString()).isEqualTo("introduction");
		assertThat(code(400, join(club, person, "a".repeat(501), null))).isEqualTo("VALIDATION");

		collectStudentIds(club);
		jdbc.update("update account set student_id = null, faculty_id = null, class_name = null where id = ?",
			accountId(person));
		assertThat(code(400, join(club, person, "Ngắn", null))).isEqualTo("VALIDATION");
		assertThat(code(422, join(club, person, INTRODUCTION, null))).isEqualTo("STUDENT_INFO_MISSING");

		jdbc.update("update club set status = 'DISSOLVED' where id = ?", club.uuid());
		assertThat(code(422, join(club, person, INTRODUCTION, null))).isEqualTo("CLUB_DISSOLVED");
		assertThat(membershipCount(club, person)).isZero();
	}

	@Test
	void linkInvitationsServeManyPeopleUntilRevokedOrExpired() throws Exception {
		Club club = newClub();
		Session first = person(club, "mot", "Phạm Thứ Nhất");
		Session second = person(club, "hai", "Phạm Thứ Hai");
		Session late = person(club, "muon", "Phạm Đến Muộn");
		JsonNode link = expect(201, invite(club, club.president(), "LINK", null));
		String token = link.path("token").asString();
		assertThat(token).matches("[0-9a-f]{32}");
		assertThat(link.path("status").asString()).isEqualTo("ACTIVE");
		assertThat(texts(link.path("allowedActions"))).containsExactly("REVOKE");

		JsonNode preview = expect(200, first.get("/invitations/" + token));
		assertThat(preview.path("club").path("name").asString()).startsWith("CLB Thử");
		assertThat(preview.path("invitedBy").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(preview.path("myMembership").isNull()).isTrue();
		assertThat(texts(preview.path("allowedActions"))).containsExactly("REQUEST_TO_JOIN");
		expect(201, join(club, first, INTRODUCTION, token));
		expect(201, join(club, second, INTRODUCTION, token));
		JsonNode after = expect(200, first.get("/invitations/" + token));
		assertThat(after.path("myMembership").path("status").asString()).isEqualTo("PENDING");
		assertThat(after.path("allowedActions").size()).isZero();
		assertThat(expect(200, club.president().get(club.path("/join-requests"))).path("content").get(0)
			.path("invitedBy").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");

		JsonNode listed = expect(200, club.president().get(club.path("/invitations?status=ACTIVE"))).path("content").get(0);
		assertThat(listed.path("useCount").asInt()).isEqualTo(2);
		String revocation = club.path("/invitations/" + link.path("id").asString() + "/revocation");
		assertThat(code(409, club.president().send("POST", revocation, "{\"version\": 9}"))).isEqualTo("VERSION_CONFLICT");
		JsonNode revoked = expect(200, club.president().send("POST", revocation,
			"{\"version\": %d}".formatted(link.path("version").asLong())));
		assertThat(revoked.path("status").asString()).isEqualTo("REVOKED");
		assertThat(revoked.path("revokedBy").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(revoked.path("allowedActions").size()).isZero();
		assertThat(code(422, club.president().send("POST", revocation,
			"{\"version\": %d}".formatted(revoked.path("version").asLong())))).isEqualTo("INVITATION_NOT_ACTIVE");
		assertThat(code(422, join(club, late, INTRODUCTION, token))).isEqualTo("INVITATION_NOT_ACTIVE");
		assertThat(expect(200, late.get("/invitations/" + token)).path("status").asString()).isEqualTo("REVOKED");

		String expired = expect(201, invite(club, club.president(), "LINK", null)).path("token").asString();
		jdbc.update("update member_invitation set expires_at = now() - interval '1 minute' where token = ?", expired);
		assertThat(code(422, join(club, late, INTRODUCTION, expired))).isEqualTo("INVITATION_NOT_ACTIVE");
		assertThat(expect(200, club.president().get(club.path("/invitations?status=EXPIRED"))).path("totalElements").asInt())
			.isEqualTo(1);
		assertThat(code(400, club.president().get(club.path("/invitations?status=SAI")))).isEqualTo("VALIDATION");
		assertThat(code(404, late.get("/invitations/khong-co"))).isEqualTo("INVITATION_NOT_FOUND");
	}

	@Test
	void emailInvitationsBelongToOnePersonAndWorkOnce() throws Exception {
		Club club = newClub();
		Session invited = person(club, "duocmoi", "Phạm Được Mời");
		Session other = person(club, "khac", "Hoàng Người Khác");
		JsonNode invitation = expect(201, invite(club, club.president(), "EMAIL", "  " + invited.email.toUpperCase() + " "));
		String token = invitation.path("token").asString();
		assertThat(invitation.path("email").asString()).isEqualTo(invited.email);
		assertThat(jdbc.queryForObject("select count(*) from mail_outbox where recipient = ? and body like ?", Integer.class,
			invited.email, "%/invite/" + token + "%")).isEqualTo(1);
		assertThat(jdbc.queryForObject("""
			select n.title from notification n join notification_recipient r on r.notification_id = n.id
			where r.account_id = ? and n.target_type = 'INVITATION' and n.target_id = ?
			""", String.class, accountId(invited), token)).startsWith("Bạn được mời gia nhập CLB Thử");

		assertThat(code(409, invite(club, club.president(), "EMAIL", invited.email))).isEqualTo("INVITATION_EXISTS");
		assertThat(code(403, other.get("/invitations/" + token))).isEqualTo("INVITATION_FOR_OTHER");
		assertThat(code(403, join(club, other, INTRODUCTION, token))).isEqualTo("INVITATION_FOR_OTHER");
		expect(201, join(club, invited, INTRODUCTION, token));
		JsonNode pending = expect(409, invite(club, club.president(), "EMAIL", invited.email));
		assertThat(pending.path("code").asString()).isEqualTo("ALREADY_MEMBER");
		assertThat(pending.path("errors").get(0).path("field").asString()).isEqualTo("email");

		jdbc.update("""
			update membership set status = 'LEFT', left_on = current_date, exit_kind = 'REJECTED', leave_reason = 'Chưa phù hợp.'
			where club_id = ? and account_id = ?
			""", club.uuid(), accountId(invited));
		JsonNode preview = expect(200, invited.get("/invitations/" + token));
		assertThat(preview.path("status").asString()).isEqualTo("USED");
		assertThat(preview.path("myMembership").path("exitKind").asString()).isEqualTo("REJECTED");
		assertThat(preview.path("myMembership").path("rejectionReason").asString()).isEqualTo("Chưa phù hợp.");
		assertThat(code(422, join(club, invited, INTRODUCTION, token))).isEqualTo("INVITATION_NOT_ACTIVE");
	}

	@Test
	void onlyInvitationManagersMayInvite() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session plain = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session stranger = person(club, "la", "Hoàng Người Lạ");

		assertThat(code(403, invite(club, plain, "LINK", null))).isEqualTo("FORBIDDEN");
		assertThat(code(403, plain.get(club.path("/invitations")))).isEqualTo("FORBIDDEN");
		assertThat(code(403, invite(club, stranger, "LINK", null))).isEqualTo("NOT_A_MEMBER");
		assertThat(code(404, stranger.get("/clubs/" + UUID.randomUUID() + "/invitations"))).isEqualTo("CLUB_NOT_FOUND");
		assertThat(field(expect(400, invite(club, club.president(), "SAI", null)))).isEqualTo("kind");
		assertThat(field(expect(400, invite(club, club.president(), "EMAIL", "khong-phai-email")))).isEqualTo("email");
		assertThat(code(409, invite(club, club.president(), "EMAIL", plain.email))).isEqualTo("ALREADY_MEMBER");
		assertThat(expect(201, invite(club, club.president(), "EMAIL", "chua-co-" + club.marker() + "@example.com"))
			.path("status").asString()).isEqualTo("ACTIVE");
		assertThat(code(404, club.president().send("POST", club.path("/invitations/" + UUID.randomUUID() + "/revocation"),
			"{\"version\": 0}"))).isEqualTo("INVITATION_NOT_FOUND");
	}

	@Test
	void invitationsOnlyWorkInTheirOwnClub() throws Exception {
		Club club = newClub();
		Club other = newClub();
		Session person = person(club, "moi", "Phạm Người Mới");
		JsonNode link = expect(201, invite(club, club.president(), "LINK", null));
		String token = link.path("token").asString();

		assertThat(code(422, join(other, person, INTRODUCTION, token))).isEqualTo("INVITATION_NOT_ACTIVE");
		assertThat(code(404, other.president().send("POST",
			other.path("/invitations/" + link.path("id").asString() + "/revocation"), "{\"version\": 0}")))
			.isEqualTo("INVITATION_NOT_FOUND");
		assertThat(jdbc.queryForObject("select use_count from member_invitation where token = ?", Integer.class, token))
			.isZero();
		assertThat(membershipCount(other, person)).isZero();
	}

	@Test
	void requestsCarryStudentInfoWhenTheClubCollectsIt() throws Exception {
		Club club = newClub();
		collectStudentIds(club);
		Session person = person(club, "moi", "Phạm Người Mới");
		expect(201, join(club, person, INTRODUCTION, null));

		JsonNode request = expect(200, club.president().get(club.path("/join-requests"))).path("content").get(0);

		assertThat(request.path("studentId").asString()).isEqualTo(StudentFixtures.studentIdOf(person.email));
		assertThat(request.path("className").asString()).isEqualTo(StudentFixtures.CLASS_NAME);
		assertThat(request.path("facultyName").asString()).isNotBlank();
	}

	@Test
	void administratorsCannotOpenInvitations() throws Exception {
		Club club = newClub();
		String token = expect(201, invite(club, club.president(), "LINK", null)).path("token").asString();
		Session administrator = person(club, "quantri", "Trần Quản Trị");
		jdbc.update("update account set account_type = 'ADMIN' where id = ?", accountId(administrator));
		administrator.send("POST", "/auth/login", """
			{"email": "%s", "password": "matkhau123"}
			""".formatted(administrator.email));

		assertThat(code(403, administrator.get("/invitations/" + token))).isEqualTo("ADMIN_ACCOUNT");
	}

	@Test
	void simultaneousRequestsCreateOneMembership() throws Exception {
		Club club = newClub();
		Session person = person(club, "moi", "Phạm Người Mới");
		Session invited = person(club, "duocmoi", "Phạm Được Mời");
		String token = expect(201, invite(club, club.president(), "EMAIL", invited.email)).path("token").asString();

		assertThat(together(() -> join(club, person, INTRODUCTION, null), () -> join(club, person, INTRODUCTION, null)))
			.containsExactlyInAnyOrder(201, 409);
		assertThat(membershipCount(club, person)).isEqualTo(1);
		assertThat(together(() -> join(club, invited, INTRODUCTION, token), () -> join(club, invited, INTRODUCTION, token)))
			.containsExactlyInAnyOrder(201, 409);
		assertThat(jdbc.queryForObject("select use_count from member_invitation where token = ?", Integer.class, token))
			.isEqualTo(1);
	}

	private List<Integer> together(Callable<HttpResponse<String>> one, Callable<HttpResponse<String>> two)
		throws Exception {
		CountDownLatch gate = new CountDownLatch(1);
		List<Integer> statuses = new ArrayList<>();
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> {
				gate.await();
				return one.call().statusCode();
			});
			var second = executor.submit(() -> {
				gate.await();
				return two.call().statusCode();
			});
			gate.countDown();
			statuses.add(first.get(30, TimeUnit.SECONDS));
			statuses.add(second.get(30, TimeUnit.SECONDS));
		}
		return statuses;
	}

	private HttpResponse<String> join(Club club, Session person, String introduction, String token) throws Exception {
		return person.send("POST", club.path("/join-requests"), body(introduction, token));
	}

	private HttpResponse<String> invite(Club club, Session actor, String kind, String email) throws Exception {
		return actor.send("POST", club.path("/invitations"), email == null ? "{\"kind\": \"%s\"}".formatted(kind)
			: "{\"kind\": \"%s\", \"email\": \"%s\"}".formatted(kind, email));
	}

	private int membershipCount(Club club, Session person) {
		return jdbc.queryForObject("select count(*) from membership where club_id = ? and account_id = ?", Integer.class,
			club.uuid(), accountId(person));
	}

	private static String body(String introduction, String token) {
		return token == null ? "{\"introduction\": \"%s\"}".formatted(introduction)
			: "{\"introduction\": \"%s\", \"invitationToken\": \"%s\"}".formatted(introduction, token);
	}

	private static String field(JsonNode problem) {
		return problem.path("errors").get(0).path("field").asString();
	}

}
