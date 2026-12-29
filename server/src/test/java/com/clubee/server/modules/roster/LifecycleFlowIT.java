package com.clubee.server.modules.roster;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.member.api.MemberStatus;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class LifecycleFlowIT extends RosterFlow {

	private static final String REASON = "Vắng nhiều buổi không báo.";

	@Test
	void joinRequestsAreApprovedOrRejectedAndCanBeSentAgain() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session accepted = person(club, "nhan", "Phạm Được Nhận");
		Session rejected = person(club, "tuchoi", "Hoàng Bị Từ Chối");
		join(club, accepted);
		join(club, rejected);
		String acceptedId = membershipOf(club, accepted);
		String rejectedId = membershipOf(club, rejected);

		assertThat(fields(expect(400, transition(club, club.president(), acceptedId, "APPROVE_PROBATION", 0, null, null))))
			.containsExactly("departmentId");
		assertThat(code(400, transition(club, club.president(), acceptedId, "SAI", 0, null, media))).isEqualTo("VALIDATION");
		assertThat(code(422, transition(club, club.president(), acceptedId, "CONFIRM", 0, "Đủ điều kiện", null)))
			.isEqualTo("INVALID_TRANSITION");
		JsonNode member = expect(200,
			transition(club, club.president(), acceptedId, "APPROVE_PROBATION", 0, "Hợp với ban", media));
		assertThat(member.path("status").asString()).isEqualTo("PROBATION");
		assertThat(member.path("joinedOn").asString()).isEqualTo(TODAY.toString());
		assertThat(member.path("department").path("name").asString()).isEqualTo("Truyền thông");
		assertThat(member.path("history").get(0).path("reason").asString()).isEqualTo("Hợp với ban");
		assertThat(member.path("departmentHistory").size()).isEqualTo(1);
		assertThat(code(409, transition(club, club.president(), acceptedId, "CONFIRM", 0, "Đủ điều kiện", null)))
			.isEqualTo("VERSION_CONFLICT");
		assertThat(titlesOf(accepted)).anyMatch(title -> title.endsWith("đã được duyệt"));

		assertThat(fields(expect(400, transition(club, club.president(), rejectedId, "REJECT", 0, "Ít", null))))
			.containsExactly("reason");
		expect(200, transition(club, club.president(), rejectedId, "REJECT", 0, "Chưa phù hợp lịch.", null));
		assertThat(code(404, club.president().get(club.path("/members/" + rejectedId)))).isEqualTo("MEMBER_NOT_FOUND");
		assertThat(code(403, rejected.get(club.path("/members")))).isEqualTo("NOT_A_MEMBER");
		JsonNode mine = directoryEntry(club, rejected).path("myMembership");
		assertThat(mine.path("exitKind").asString()).isEqualTo("REJECTED");
		assertThat(mine.path("rejectionReason").asString()).isEqualTo("Chưa phù hợp lịch.");

		join(club, rejected);
		assertThat(membershipOf(club, rejected)).isNotEqualTo(rejectedId);
		JsonNode waiting = expect(200, club.president().get(club.path("/join-requests"))).path("content").get(0);
		assertThat(waiting.path("pastMemberships").get(0).path("exitKind").asString()).isEqualTo("REJECTED");
		expect(200, transition(club, club.president(), membershipOf(club, rejected), "APPROVE_ACTIVE", 0, null, media));
		assertThat(expect(200, rejected.get(club.path("/members"))).path("totalElements").asInt()).isEqualTo(3);
		assertThat(kindsOf(club, rejected)).containsExactly("JOIN");

		jdbc.update("update club_settings set probation_step = false where club_id = ?", club.uuid());
		Session late = person(club, "muon", "Phạm Đến Muộn");
		join(club, late);
		assertThat(code(422, transition(club, club.president(), membershipOf(club, late), "APPROVE_PROBATION", 0, null, media)))
			.isEqualTo("INVALID_TRANSITION");
	}

	@Test
	void ranksDecideWhoMayChangeAMember() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session deputy = member(club, "pho", "Đỗ Phó Nhiệm", media, MemberStatus.ACTIVE);
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.PROBATION);
		assign(club, "VICE_PRESIDENT", deputy, club.id());
		String president = membershipOf(club, club.president());

		assertThat(code(403, transition(club, an, membershipOf(club, deputy), "REMOVE", 0, REASON, null)))
			.isEqualTo("FORBIDDEN");
		assertThat(code(403, transition(club, deputy, president, "REMOVE", versionOf(president), REASON, null)))
			.isEqualTo("LEVEL_TOO_HIGH");
		assertThat(code(422, transition(club, deputy, membershipOf(club, deputy), "PUT_ON_LEAVE", 0, REASON, null)))
			.isEqualTo("SELF_TRANSITION");
		assertThat(expect(200, transition(club, deputy, membershipOf(club, an), "CONFIRM", 0, "Đủ điều kiện", null))
			.path("status").asString()).isEqualTo("ACTIVE");
		assertThat(code(404, transition(club, deputy, UUID.randomUUID().toString(), "REMOVE", 0, REASON, null)))
			.isEqualTo("MEMBER_NOT_FOUND");
	}

	@Test
	void leaveWaitsUntilStandingPositionsEnd() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session deputy = member(club, "pho", "Đỗ Phó Nhiệm", media, MemberStatus.ACTIVE);
		assign(club, "VICE_PRESIDENT", deputy, club.id());
		String requests = club.path("/my-membership/leave-requests");

		JsonNode own = expect(200, deputy.get(club.path("/my-membership")));
		assertThat(texts(own.path("leaveBlockers"))).singleElement().asString().contains("Phó chủ nhiệm");
		assertThat(code(422, deputy.send("POST", requests, reason("Đi thực tập xa.")))).isEqualTo("HOLDS_STANDING_POSITION");
		assertThat(code(422, transition(club, club.president(), membershipOf(club, deputy), "PUT_ON_LEAVE", 0, REASON, null)))
			.isEqualTo("HOLDS_STANDING_POSITION");

		assertThat(fields(expect(400, an.send("POST", requests, reason("Bận"))))).containsExactly("reason");
		JsonNode sent = expect(201, an.send("POST", requests, reason("Đi thực tập xa.")));
		assertThat(sent.path("leaveRequest").path("status").asString()).isEqualTo("PENDING");
		assertThat(texts(sent.path("allowedActions"))).containsExactly("WITHDRAW_LEAVE_REQUEST", "RESIGN");
		assertThat(code(409, an.send("POST", requests, reason("Đi thực tập xa.")))).isEqualTo("LEAVE_REQUEST_EXISTS");
		String firstId = sent.path("leaveRequest").path("id").asString();
		expect(200, an.send("POST", requests + "/" + firstId + "/withdrawal", "{\"version\": 0}"));
		assertThat(code(422, an.send("POST", requests + "/" + firstId + "/withdrawal", "{\"version\": 1}")))
			.isEqualTo("REQUEST_CLOSED");
		expect(201, an.send("POST", requests, reason("Đi thực tập xa.")));

		assertThat(code(403, an.get(club.path("/leave-requests")))).isEqualTo("FORBIDDEN");
		JsonNode waiting = expect(200, deputy.get(club.path("/leave-requests"))).path("content");
		assertThat(waiting.size()).isEqualTo(1);
		assertThat(texts(waiting.get(0).path("allowedActions"))).containsExactly("APPROVE", "REJECT");
		String decision = club.path("/leave-requests/" + waiting.get(0).path("id").asString() + "/decision");
		assertThat(fields(expect(400, deputy.send("POST", decision, "{\"action\": \"REJECT\", \"note\": \"\", \"version\": 0}"))))
			.containsExactly("note");
		assertThat(expect(200, deputy.send("POST", decision, "{\"action\": \"APPROVE\", \"version\": 0}"))
			.path("status").asString()).isEqualTo("APPROVED");
		assertThat(code(422, deputy.send("POST", decision, "{\"action\": \"APPROVE\", \"version\": 1}")))
			.isEqualTo("REQUEST_CLOSED");
		assertThat(expect(200, deputy.get(club.path("/leave-requests?status=DECIDED"))).path("totalElements").asInt())
			.isEqualTo(2);

		JsonNode away = expect(200, an.get(club.path("/my-membership")));
		assertThat(away.path("status").asString()).isEqualTo("ON_LEAVE");
		assertThat(texts(away.path("allowedActions"))).containsExactly("RETURN", "RESIGN");
		expect(200, an.send("POST", club.path("/my-membership/transitions"),
			"{\"action\": \"RETURN\", \"version\": %d}".formatted(away.path("version").asLong())));
		assertThat(kindsOf(club, an)).containsExactly("RETURN", "ON_LEAVE");
	}

	@Test
	void unfinishedBusinessBlocksResigning() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.ACTIVE);
		assign(club, "DEPARTMENT_HEAD", an, media.id());
		String fund = expect(200, an.get(club.path("/funds"))).path("content").get(0).path("id").asString();
		expect(201, an.send("POST", club.path("/advances"), """
			{"fundId": "%s", "amount": 200000, "purpose": "Mua loa", "category": "EQUIPMENT", "settleBy": "%s"}
			""".formatted(fund, TODAY.plusDays(14))));
		String event = event(club, an).path("id").asString();
		addStaff(club, event, subcommittee(club, event, "Sân khấu"), binh);
		expect(201, createTask(club, club.president(), an, "CLUB", null, "Thuê loa"));
		expect(201, createTask(club, an, binh, "EVENT", event, "In vé mời"));
		loan(club, an, "Đàn Guitar", true);

		JsonNode own = expect(200, an.get(club.path("/my-membership")));
		List<String> blockers = new ArrayList<>();
		own.path("resignBlockers").forEach(row -> blockers.add(row.path("kind").asString() + ": " + row.path("title").asString()));
		assertThat(blockers).containsExactly("POSITION: Trưởng ban Truyền thông", "POSITION: Trưởng BTC Đêm nhạc",
			"TASK: Thuê loa", "TASK_REVIEW: In vé mời", "ADVANCE: Mua loa (200.000 đ)", "ASSET_LOAN: 2 Đàn Guitar");
		assertThat(code(422, resign(club, an, own.path("version").asLong(), "Bận học kỳ cuối."))).isEqualTo("RESIGN_BLOCKED");

		JsonNode clean = expect(200, binh.get(club.path("/my-membership")));
		assertThat(clean.path("resignBlockers").get(0).path("kind").asString()).isEqualTo("TASK");
		Session dung = member(club, "dung", "Lý Văn Dũng", media, MemberStatus.ON_LEAVE);
		assertThat(fields(expect(400, resign(club, dung, 0, "")))).containsExactly("reason");
		JsonNode left = expect(200, resign(club, dung, 0, "Bận học kỳ cuối."));
		assertThat(left.path("status").asString()).isEqualTo("LEFT");
		assertThat(left.path("allowedActions").size()).isZero();
		assertThat(code(403, dung.get(club.path("/my-membership")))).isEqualTo("NOT_A_MEMBER");
		assertThat(kindsOf(club, dung)).containsExactly("RESIGN");
		assertThat(titlesOf(club.president())).anyMatch(title -> title.startsWith("Lý Văn Dũng đã rời"));
	}

	@Test
	void removalKeepsEverythingLeftBehind() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.ACTIVE);
		expect(201, an.send("POST", club.path("/my-membership/leave-requests"), reason("Đi thực tập xa.")));
		assign(club, "DEPARTMENT_HEAD", an, media.id());
		String event = event(club, an).path("id").asString();
		String stage = subcommittee(club, event, "Sân khấu");
		addStaff(club, event, stage, an);
		addStaff(club, event, stage, binh);
		expect(201, createTask(club, club.president(), an, "CLUB", null, "Thuê loa"));
		expect(201, createTask(club, an, binh, "EVENT", event, "In vé mời"));
		loan(club, an, "Đàn Guitar", true);
		loan(club, an, "Trống Cajon", false);
		String id = membershipOf(club, an);

		JsonNode removed = expect(200, transition(club, club.president(), id, "REMOVE", versionOf(id), REASON, null));

		assertThat(removed.path("status").asString()).isEqualTo("LEFT");
		assertThat(removed.path("exitKind").asString()).isEqualTo("REMOVED");
		assertThat(removed.path("leftOn").asString()).isEqualTo(TODAY.toString());
		assertThat(removed.path("backlogCount").asInt()).isEqualTo(5);
		assertThat(jdbc.queryForList("select kind from member_backlog_item where membership_id = ? order by kind",
			String.class, UUID.fromString(id))).containsExactly("ASSET_LOAN", "POSITION", "POSITION", "TASK", "TASK_REVIEW");
		assertThat(jdbc.queryForList("select status from asset_loan where club_id = ? order by status", String.class,
			club.uuid())).containsExactly("ON_LOAN", "REJECTED");
		assertThat(jdbc.queryForObject("select status from leave_request where membership_id = ?", String.class,
			UUID.fromString(id))).isEqualTo("CLOSED");
		assertThat(jdbc.queryForObject("select lead_account_id from club_event where id = ?", UUID.class,
			UUID.fromString(event))).isNull();
		assertThat(jdbc.queryForObject("""
			select count(*) from event_staff where account_id = ? and left_at is null
			""", Integer.class, accountId(an))).isZero();
		assertThat(jdbc.queryForObject("""
			select count(*) from position_assignment where club_id = ? and account_id = ? and revoked_at is null
			""", Integer.class, club.uuid(), accountId(an))).isZero();
		assertThat(code(403, an.get(club.path("/members")))).isEqualTo("NOT_A_MEMBER");
		assertThat(kindsOf(club, an)).containsExactlyInAnyOrder("REMOVED", "REVOKE_ROLE", "REVOKE_ROLE",
			"GRANT_ROLE", "GRANT_ROLE");
		assertClubWorks(club, binh);

		join(club, an);
		expect(200, transition(club, club.president(), membershipOf(club, an), "APPROVE_ACTIVE", 0, null, media));
		assertThat(expect(200, an.get(club.path("/events/" + event))).path("lead").isNull()).isTrue();
		assertThat(code(403, createTask(club, an, binh, "EVENT", event, "Việc mới"))).isEqualTo("SCOPE_FORBIDDEN");
	}

	@Test
	void theLastAdministratorStaysAndNothingChanges() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session deputy = member(club, "pho", "Đỗ Phó Nhiệm", media, MemberStatus.ACTIVE);
		assign(club, "VICE_PRESIDENT", deputy, club.id());
		String event = event(club, deputy).path("id").asString();
		expect(201, createTask(club, club.president(), deputy, "CLUB", null, "Thuê loa"));
		jdbc.update("update position_assignment set end_on = ? where club_id = ? and account_id = ?", TODAY.plusDays(5),
			club.uuid(), accountId(club.president()));
		String id = membershipOf(club, deputy);

		JsonNode refused = expect(422, transition(club, club.president(), id, "REMOVE", versionOf(id), REASON, null));

		assertThat(refused.path("code").asString()).isEqualTo("LAST_PRESIDENT");
		assertThat(refused.path("detail").asString()).contains("Đỗ Phó Nhiệm");
		assertThat(jdbc.queryForObject("select status from membership where id = ?", String.class, UUID.fromString(id)))
			.isEqualTo("ACTIVE");
		assertThat(jdbc.queryForObject("select lead_account_id from club_event where id = ?", UUID.class,
			UUID.fromString(event))).isEqualTo(accountId(deputy));
		assertThat(jdbc.queryForObject("""
			select count(*) from position_assignment where club_id = ? and account_id = ? and revoked_at is null
			""", Integer.class, club.uuid(), accountId(deputy))).isEqualTo(2);
		assertThat(jdbc.queryForObject("select count(*) from member_backlog_item where club_id = ?", Integer.class,
			club.uuid())).isZero();
		assertThat(kindsOf(club, deputy)).containsExactly("GRANT_ROLE", "GRANT_ROLE");
	}

	@Test
	void departmentTransferMovesEveryoneOrNobody() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Department logistics = department(club, "Hậu cần");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.PROBATION);
		Session head = member(club, "head", "Đỗ Trưởng Ban", media, MemberStatus.ACTIVE);
		assign(club, "DEPARTMENT_HEAD", head, media.id());
		String anId = membershipOf(club, an);
		String binhId = membershipOf(club, binh);
		String headId = membershipOf(club, head);

		assertThat(code(403, transfer(club, an, logistics, row(binhId, 0)))).isEqualTo("FORBIDDEN");
		JsonNode stale = expect(409, transfer(club, club.president(), logistics, row(anId, 0), row(binhId, 7)));
		assertThat(stale.path("code").asString()).isEqualTo("VERSION_CONFLICT");
		assertThat(fields(stale)).containsExactly("members[1]");
		assertThat(code(422, transfer(club, club.president(), logistics, row(anId, 0), row(headId, 0))))
			.isEqualTo("HOLDS_DEPARTMENT_POSITION");
		assertThat(fields(expect(400, transfer(club, club.president(), media, row(anId, 0))))).containsExactly("members[0]");
		assertThat(fields(expect(400, transfer(club, club.president(), logistics, row(anId, 0), row(anId, 0)))))
			.containsExactly("members");
		assertThat(fields(expect(400, transfer(club, club.president(), logistics)))).containsExactly("members");
		assertThat(versionOf(anId)).isZero();

		JsonNode moved = expect(200, transfer(club, club.president(), logistics, row(anId, 0), row(binhId, 0)));
		assertThat(moved.path("toDepartment").path("name").asString()).isEqualTo("Hậu cần");
		assertThat(moved.path("members").size()).isEqualTo(2);
		expect(200, transfer(club, club.president(), media, row(anId, 1)));
		JsonNode stints = expect(200, club.president().get(club.path("/members/" + anId))).path("departmentHistory");
		assertThat(stints.size()).isEqualTo(2);
		assertThat(stints.get(0).path("fromOn").asString()).isEqualTo(TODAY.toString());
		assertThat(stints.get(0).path("toOn").isNull()).isTrue();
		assertThat(stints.get(1).path("toOn").asString()).isEqualTo(TODAY.minusDays(1).toString());
		assertThat(kindsOf(club, an)).containsExactly("TRANSFER", "TRANSFER");
		assertThat(titlesOf(binh)).anyMatch(title -> title.endsWith("chuyển sang Ban Hậu cần"));
	}

	@Test
	void leavingAlsoReleasesEventsSharedWithOtherClubs() throws Exception {
		Club host = newClub();
		Club partner = newClub();
		Department media = department(partner, "Truyền thông");
		Session an = member(partner, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		String event = event(host, host.president()).path("id").asString();
		String stage = subcommittee(host, event, "Sân khấu");
		String eventPath = host.path("/events/" + event);
		expect(201, host.president().send("POST", eventPath + "/co-hosts",
			"{\"clubId\": \"%s\", \"message\": \"\"}".formatted(partner.id())));
		JsonNode invitation = expect(200, partner.president().get(partner.path("/co-host-invitations"))).get(0);
		expect(200, partner.president().send("POST",
			partner.path("/co-host-invitations/" + invitation.path("id").asString() + "/decision"),
			"{\"decision\": \"ACCEPT\", \"note\": \"\", \"version\": %d}".formatted(invitation.path("version").asLong())));
		expect(200, host.president().send("POST", eventPath + "/subcommittees/" + stage + "/members",
			"{\"userId\": \"%s\", \"coHostId\": \"%s\"}".formatted(accountId(an), invitation.path("id").asString())));
		expect(200, host.president().send("PUT", eventPath + "/subcommittees/" + stage + "/lead",
			"{\"userId\": \"%s\", \"reason\": \"\"}".formatted(accountId(an))));
		assertThat(expect(200, an.get(partner.path("/my-membership"))).path("resignBlockers").get(0).path("clubId").asString())
			.isEqualTo(host.id());
		String id = membershipOf(partner, an);

		expect(200, transition(partner, partner.president(), id, "REMOVE", versionOf(id), REASON, null));

		JsonNode subcommittee = expect(200, host.president().get(eventPath + "/subcommittees")).get(0);
		assertThat(subcommittee.path("lead").isNull()).isTrue();
		assertThat(jdbc.queryForObject("select count(*) from event_staff where account_id = ? and left_at is null",
			Integer.class, accountId(an))).isZero();
		assertThat(jdbc.queryForObject("select count(*) from member_backlog_item where membership_id = ?", Integer.class,
			UUID.fromString(id))).isZero();
		assertThat(titlesOf(host.president())).anyMatch(title -> title.contains("Nguyễn Văn An"));
		assertClubWorks(host, host.president());
		assertClubWorks(partner, partner.president());
	}

	@Test
	void workAssignedDuringARemovalNeverEscapesTheBacklog() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		for (int round = 0; round < 3; round++) {
			Session an = member(club, "an" + round, "Nguyễn Văn An", media, MemberStatus.ACTIVE);
			String id = membershipOf(club, an);
			String title = "Việc đua " + round;
			List<Integer> statuses = together(
				() -> createTask(club, club.president(), an, "CLUB", null, title),
				() -> transition(club, club.president(), id, "REMOVE", 0, REASON, null));

			assertThat(statuses.get(1)).isEqualTo(200);
			int tasks = jdbc.queryForObject("select count(*) from club_task where club_id = ? and owner_id = ?", Integer.class,
				club.uuid(), accountId(an));
			assertThat(tasks).isEqualTo(statuses.get(0) == 201 ? 1 : 0);
			assertThat(jdbc.queryForObject("select count(*) from member_backlog_item where membership_id = ? and kind = 'TASK'",
				Integer.class, UUID.fromString(id))).isEqualTo(tasks);
		}
	}

	private void assertClubWorks(Club club, Session viewer) throws Exception {
		for (String path : List.of("/members", "/positions", "/events", "/tasks", "/roles", "/personnel-changes")) {
			Session session = path.equals("/personnel-changes") ? club.president() : viewer;
			assertThat(session.get(club.path(path)).statusCode()).as(path).isEqualTo(200);
		}
	}

	private void join(Club club, Session person) throws Exception {
		expect(201, person.send("POST", club.path("/join-requests"),
			"{\"introduction\": \"Mình muốn tập đệm hát cùng mọi người.\"}"));
	}

	private HttpResponse<String> resign(Club club, Session person, long version, String reason) throws Exception {
		return person.send("POST", club.path("/my-membership/transitions"),
			"{\"action\": \"RESIGN\", \"version\": %d, \"reason\": \"%s\"}".formatted(version, reason));
	}

	private HttpResponse<String> transfer(Club club, Session actor, Department target, String... rows) throws Exception {
		return actor.send("POST", club.path("/department-transfers"),
			"{\"toDepartmentId\": \"%s\", \"members\": [%s]}".formatted(target.id(), String.join(", ", rows)));
	}

	private List<String> kindsOf(Club club, Session person) throws Exception {
		List<String> kinds = new ArrayList<>();
		expect(200, club.president().get(club.path("/personnel-changes?size=100&userId=" + accountId(person))))
			.path("content").forEach(row -> kinds.add(row.path("kind").asString()));
		return kinds;
	}

	private JsonNode directoryEntry(Club club, Session person) throws Exception {
		for (JsonNode row : expect(200, person.get("/clubs?size=200&q=" + club.marker())).path("content")) {
			if (row.path("id").asString().equals(club.id())) {
				return row;
			}
		}
		throw new AssertionError("Missing club in directory");
	}

	private List<String> titlesOf(Session person) {
		return jdbc.queryForList("""
			select n.title from notification n join notification_recipient r on r.notification_id = n.id
			where r.account_id = ?
			""", String.class, accountId(person));
	}

	private static String reason(String text) {
		return "{\"reason\": \"%s\"}".formatted(text);
	}

	private static String row(String membershipId, long version) {
		return "{\"membershipId\": \"%s\", \"version\": %d}".formatted(membershipId, version);
	}

	private static List<String> fields(JsonNode problem) {
		List<String> fields = new ArrayList<>();
		problem.path("errors").forEach(error -> fields.add(error.path("field").asString()));
		return fields;
	}

}
