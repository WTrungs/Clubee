package com.clubee.server.modules.roster;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.member.api.MemberStatus;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class BacklogFlowIT extends RosterFlow {

	@Test
	void everythingLeftBehindFindsANewOwner() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.ACTIVE);
		member(club, "chi", "Phạm Thị Chi", media, MemberStatus.ON_LEAVE);
		makeTreasurer(club, an);
		String event = event(club, an).path("id").asString();
		addStaff(club, event, subcommittee(club, event, "Sân khấu"), binh);
		String owned = expect(201, createTask(club, club.president(), an, "CLUB", null, "Thuê loa", binh)).path("id").asString();
		String reviewed = expect(201, createTask(club, an, binh, "EVENT", event, "In vé mời")).path("id").asString();
		JsonNode loan = loan(club, an, "Đàn Guitar", true);
		remove(club, an);

		JsonNode page = expect(200, club.president().get(club.path("/backlog-items?status=OPEN")));
		assertThat(texts(page, "kind")).containsExactly("POSITION", "POSITION", "TASK", "TASK_REVIEW", "ASSET_LOAN");
		assertThat(texts(page, "title")).containsExactly("Thủ quỹ", "Trưởng BTC", "Thuê loa", "In vé mời", "2 Đàn Guitar");
		assertThat(page.path("size").asInt()).isEqualTo(50);
		page.path("content").forEach(row -> {
			assertThat(row.path("formerMember").path("fullName").asString()).isEqualTo("Nguyễn Văn An");
			assertThat(row.path("actionRequired").asBoolean()).isTrue();
		});
		JsonNode treasurer = page.path("content").get(0);
		JsonNode lead = page.path("content").get(1);
		JsonNode task = page.path("content").get(2);
		JsonNode review = page.path("content").get(3);
		JsonNode asset = page.path("content").get(4);
		assertThat(lead.path("position").path("eventName").asString()).isEqualTo("Đêm nhạc");
		assertThat(task.path("task").path("counterpart").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(review.path("task").path("scopeName").asString()).isEqualTo("Đêm nhạc");
		assertThat(asset.path("loan").path("loanId").asString()).isEqualTo(loan.path("id").asString());
		assertThat(texts(expect(200, club.president().get(club.path("/backlog-items?kind=TASK&formerMemberId="
			+ accountId(an)))), "title")).containsExactly("Thuê loa");
		assertThat(expect(200, club.president().get(club.path("/backlog-items?formerMemberId=khac"))).path("totalElements")
			.asInt()).isZero();
		assertThat(code(400, club.president().get(club.path("/backlog-items?status=SAI")))).isEqualTo("VALIDATION");
		assertThat(code(403, binh.get(club.path("/backlog-items")))).isEqualTo("FORBIDDEN");
		assertThat(code(403, an.get(club.path("/backlog-items")))).isEqualTo("NOT_A_MEMBER");

		String taskItem = club.path("/backlog-items/" + task.path("id").asString());
		assertThat(code(403, binh.get(taskItem + "/candidates"))).isEqualTo("FORBIDDEN");
		assertThat(code(403, resolve(club, binh, task, "REASSIGN", binh, null, 0))).isEqualTo("FORBIDDEN");
		assertThat(jdbc.queryForObject("select version from member_backlog_item where id = ?", Integer.class,
			UUID.fromString(task.path("id").asString()))).isZero();

		assertThat(candidates(club, task, "")).containsExactly("Lê Chủ Nhiệm", "Trần Thị Bình");
		assertThat(candidates(club, task, "?q=binh")).containsExactly("Trần Thị Bình");
		assertThat(code(409, resolve(club, club.president(), task, "REASSIGN", binh, null, 7))).isEqualTo("VERSION_CONFLICT");
		assertThat(fields(expect(400, resolve(club, club.president(), task, "DISMISS", null, "Không cần nữa", 0))))
			.containsExactly("action");
		assertThat(fields(expect(400, resolve(club, club.president(), task, "REASSIGN", an, null, 0))))
			.containsExactly("userId");
		JsonNode reassigned = expect(200, resolve(club, club.president(), task, "REASSIGN", binh, null, 0));
		assertThat(reassigned.path("status").asString()).isEqualTo("RESOLVED");
		assertThat(reassigned.path("resolution").path("person").path("fullName").asString()).isEqualTo("Trần Thị Bình");
		assertThat(reassigned.path("resolvedNote").isNull()).isTrue();
		assertThat(reassigned.path("allowedActions").size()).isZero();
		assertThat(code(422, resolve(club, club.president(), reassigned, "REASSIGN", binh, null,
			reassigned.path("version").asLong()))).isEqualTo("BACKLOG_RESOLVED");
		JsonNode owner = expect(200, binh.get(club.path("/tasks/" + owned)));
		assertThat(owner.path("owner").path("fullName").asString()).isEqualTo("Trần Thị Bình");
		assertThat(owner.path("collaborators").isArray()).isTrue();
		assertThat(owner.path("collaborators").size()).isZero();
		assertThat(changesOf(owned)).containsExactlyInAnyOrder(
			"OWNER: Giao lại cho Trần Thị Bình (thay Nguyễn Văn An đã rời CLB).",
			"COLLABORATORS: Giao lại cho Trần Thị Bình (thay Nguyễn Văn An đã rời CLB).");
		assertThat(titlesOf(binh)).contains("Bạn được giao lại việc Thuê loa");

		assertThat(candidates(club, review, "")).containsExactly("Lê Chủ Nhiệm");
		assertThat(fields(expect(400, resolve(club, club.president(), review, "REASSIGN", binh, null, 0))))
			.containsExactly("userId");
		expect(200, resolve(club, club.president(), review, "REASSIGN", club.president(), null, 0));
		assertThat(changesOf(reviewed)).containsExactly(
			"ASSIGNER: Giao lại cho Lê Chủ Nhiệm (thay Nguyễn Văn An đã rời CLB).");
		assertThat(expect(200, club.president().get(club.path("/tasks/" + reviewed))).path("assigner").path("fullName")
			.asString()).isEqualTo("Lê Chủ Nhiệm");

		assertThat(texts(treasurer.path("allowedActions"))).containsExactly("APPOINT", "DISMISS");
		assertThat(candidates(club, treasurer, "")).containsExactly("Lê Chủ Nhiệm", "Trần Thị Bình");
		expect(200, resolve(club, club.president(), treasurer, "APPOINT", binh, null, 0));
		assertThat(jdbc.queryForObject("""
			select count(*) from position_assignment where club_id = ? and account_id = ? and role = 'TREASURER'
				and revoked_at is null and start_on = ?
			""", Integer.class, club.uuid(), accountId(binh), TODAY)).isEqualTo(1);
		assertThat(titlesOf(binh)).contains("Bạn được gán chức Thủ quỹ");

		expect(200, resolve(club, club.president(), lead, "APPOINT", binh, null, 0));
		assertThat(expect(200, binh.get(club.path("/events/" + event))).path("lead").path("fullName").asString())
			.isEqualTo("Trần Thị Bình");
		expect(201, createTask(club, binh, binh, "EVENT", event, "Dựng sân khấu"));

		assertThat(asset.path("allowedActions").size()).isZero();
		expect(200, club.president().send("POST", club.path("/asset-loans/" + loan.path("id").asString() + "/return"), """
			{"good": 2, "damaged": 0, "lost": 0, "note": "", "version": %d}
			""".formatted(loan.path("version").asLong())));
		assertThat(expect(200, club.president().get(club.path("/backlog-items?status=OPEN"))).path("totalElements").asInt())
			.isZero();
		JsonNode settled = expect(200, club.president().get(club.path("/backlog-items?kind=ASSET_LOAN"))).path("content").get(0);
		assertThat(settled.path("resolvedNote").asString()).isEqualTo("Tài sản đã được nhận trả.");
		assertThat(settled.path("resolution").isNull()).isTrue();
		assertThat(expect(200, club.president().get(club.path("/members/" + membershipOf(club, an)))).path("backlogCount")
			.asInt()).isZero();
	}

	@Test
	void standingPositionsWaitForAuthorityAndARunningTerm() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session deputy = member(club, "pho", "Đỗ Phó Nhiệm", media, MemberStatus.ACTIVE);
		Session treasurer = member(club, "quy", "Vũ Thủ Quỹ", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.ACTIVE);
		assign(club, "VICE_PRESIDENT", deputy, club.id());
		makeTreasurer(club, treasurer);
		remove(club, treasurer);

		JsonNode blocked = expect(200, deputy.get(club.path("/backlog-items"))).path("content").get(0);
		assertThat(texts(blocked.path("allowedActions"))).containsExactly("DISMISS");
		assertThat(blocked.path("appointBlockedReason").asString()).contains("cấp thấp hơn");
		JsonNode refused = expect(403, resolve(club, deputy, blocked, "APPOINT", binh, null, 0));
		assertThat(refused.path("code").asString()).isEqualTo("LEVEL_TOO_HIGH");
		assertThat(refused.path("detail").asString()).isEqualTo(blocked.path("appointBlockedReason").asString());

		jdbc.update("update term set start_on = ?, end_on = ? where club_id = ?", TODAY.minusDays(20), TODAY.minusDays(1),
			club.uuid());
		jdbc.update("update position_assignment set start_on = ?, end_on = ? where club_id = ? and revoked_at is null",
			TODAY.minusDays(10), TODAY.minusDays(1), club.uuid());
		JsonNode overdue = expect(200, club.president().get(club.path("/backlog-items"))).path("content").get(0);
		assertThat(overdue.path("appointBlockedReason").asString()).startsWith("Nhiệm kỳ đã quá ngày kết thúc");
		assertThat(code(422, resolve(club, club.president(), overdue, "APPOINT", binh, null, 0))).isEqualTo("TERM_OVERDUE");

		assertThat(fields(expect(400, resolve(club, deputy, blocked, "DISMISS", null, "Ít", 0)))).containsExactly("reason");
		JsonNode dismissed = expect(200, resolve(club, deputy, blocked, "DISMISS", null, "Phó chủ nhiệm kiêm nhiệm.", 0));
		assertThat(dismissed.path("resolution").path("reason").asString()).isEqualTo("Phó chủ nhiệm kiêm nhiệm.");
		assertThat(dismissed.path("resolution").path("person").isNull()).isTrue();
		assertThat(dismissed.path("resolution").path("by").path("fullName").asString()).isEqualTo("Đỗ Phó Nhiệm");
	}

	@Test
	void subcommitteeLeadsLeadOnlyOneSubcommittee() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.ACTIVE);
		Session dung = person(club, "dung", "Lý Văn Dũng");
		String event = event(club, club.president()).path("id").asString();
		String stage = subcommittee(club, event, "Sân khấu");
		String logistics = subcommittee(club, event, "Hậu cần");
		addStaff(club, event, stage, an);
		addStaff(club, event, logistics, binh);
		lead(club, event, stage, an);
		lead(club, event, logistics, binh);
		expect(200, club.president().send("POST",
			club.path("/events/" + event + "/subcommittees/" + stage + "/collaborators"),
			"{\"email\": \"%s\"}".formatted(dung.email)));
		enroll(club, dung, media, MemberStatus.PROBATION, 5);
		remove(club, an);

		JsonNode item = expect(200, club.president().get(club.path("/backlog-items"))).path("content").get(0);
		assertThat(item.path("title").asString()).isEqualTo("Trưởng tiểu ban Sân khấu");
		assertThat(item.path("position").path("scopeName").asString()).isEqualTo("Tiểu ban Sân khấu");
		assertThat(candidates(club, item, "")).containsExactly("Lê Chủ Nhiệm", "Lý Văn Dũng");
		assertThat(code(422, resolve(club, club.president(), item, "APPOINT", binh, null, 0))).isEqualTo("LEAD_TAKEN");
		expect(200, resolve(club, club.president(), item, "APPOINT", dung, null, 0));

		assertThat(jdbc.queryForObject("select lead_account_id from event_subcommittee where id = ?", UUID.class,
			UUID.fromString(stage))).isEqualTo(accountId(dung));
		assertThat(jdbc.queryForList("select kind from event_staff where account_id = ? and left_at is null", String.class,
			accountId(dung))).containsExactly("MEMBER");
		assertThat(expect(200, dung.get(club.path("/events/" + event + "/subcommittees"))).size()).isEqualTo(2);
		expect(200, club.president().get(club.path("/members")));
	}

	@Test
	void cancelledEventsNeedNoNewLead() throws Exception {
		Club club = newClub();
		Club other = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		JsonNode event = event(club, an);
		remove(club, an);
		JsonNode item = expect(200, club.president().get(club.path("/backlog-items"))).path("content").get(0);
		assertThat(code(404, other.president().get(other.path("/backlog-items/" + item.path("id").asString() + "/candidates"))))
			.isEqualTo("BACKLOG_NOT_FOUND");
		assertThat(code(404, resolve(other, other.president(), item, "DISMISS", null, "Không cần thay.", 0)))
			.isEqualTo("BACKLOG_NOT_FOUND");

		String path = club.path("/events/" + event.path("id").asString());
		expect(200, club.president().send("POST", path + "/transitions", """
			{"action": "CANCEL", "version": %d, "reason": "Hủy do thời tiết xấu"}
			""".formatted(expect(200, club.president().get(path)).path("version").asLong())));

		JsonNode settled = expect(200, club.president().get(club.path("/backlog-items?status=RESOLVED"))).path("content").get(0);
		assertThat(settled.path("resolvedNote").asString()).isEqualTo("Sự kiện đã hủy.");
		JsonNode refused = expect(422, resolve(club, club.president(), settled, "DISMISS", null, "Không cần thay.", 0));
		assertThat(refused.path("code").asString()).isEqualTo("BACKLOG_RESOLVED");
		assertThat(refused.path("detail").asString()).isEqualTo("Mục này đã xong: Sự kiện đã hủy.");
	}

	@Test
	void simultaneousResolutionsHaveOneWinner() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session binh = member(club, "binh", "Trần Thị Bình", media, MemberStatus.ACTIVE);
		Session chi = member(club, "chi", "Phạm Thị Chi", media, MemberStatus.ACTIVE);
		makeTreasurer(club, an);
		remove(club, an);
		JsonNode item = expect(200, club.president().get(club.path("/backlog-items"))).path("content").get(0);

		assertThat(together(() -> resolve(club, club.president(), item, "APPOINT", binh, null, 0),
			() -> resolve(club, club.president(), item, "APPOINT", chi, null, 0))).containsExactlyInAnyOrder(200, 409);
		assertThat(jdbc.queryForObject("""
			select count(*) from position_assignment where club_id = ? and role = 'TREASURER' and revoked_at is null
			""", Integer.class, club.uuid())).isEqualTo(1);
	}

	private void makeTreasurer(Club club, Session member) throws Exception {
		String id = assign(club, "VICE_PRESIDENT", member, club.id()).path("id").asString();
		jdbc.update("""
			update position_assignment set role = 'TREASURER', assignment_snapshot = null,
				club_role_id = (select id from org_club_role where club_id = ? and template_key = 'TREASURER')
			where id = ?
			""", club.uuid(), UUID.fromString(id));
	}

	private void remove(Club club, Session member) throws Exception {
		String id = membershipOf(club, member);
		expect(200, transition(club, club.president(), id, "REMOVE", versionOf(id), "Vắng nhiều buổi không báo.", null));
	}

	private void lead(Club club, String event, String subcommittee, Session member) throws Exception {
		expect(200, club.president().send("PUT", club.path("/events/" + event + "/subcommittees/" + subcommittee + "/lead"),
			"{\"userId\": \"%s\", \"reason\": \"\"}".formatted(accountId(member))));
	}

	private HttpResponse<String> resolve(Club club, Session actor, JsonNode item, String action, Session person,
		String reason, long version) throws Exception {
		return actor.send("POST", club.path("/backlog-items/" + item.path("id").asString() + "/resolution"), """
			{"action": "%s", "userId": %s, "reason": %s, "version": %d}
			""".formatted(action, quoted(person == null ? null : accountId(person).toString()), quoted(reason), version));
	}

	private List<String> candidates(Club club, JsonNode item, String query) throws Exception {
		List<String> names = new ArrayList<>();
		expect(200, club.president().get(club.path("/backlog-items/" + item.path("id").asString() + "/candidates" + query)))
			.forEach(row -> names.add(row.path("fullName").asString()));
		return names;
	}

	private List<String> changesOf(String taskId) {
		return jdbc.queryForList("select field || ': ' || reason from task_change where task_id = ? order by at",
			String.class, UUID.fromString(taskId));
	}

	private List<String> titlesOf(Session person) {
		return jdbc.queryForList("""
			select n.title from notification n join notification_recipient r on r.notification_id = n.id
			where r.account_id = ?
			""", String.class, accountId(person));
	}

	private static List<String> texts(JsonNode page, String field) {
		List<String> values = new ArrayList<>();
		page.path("content").forEach(row -> values.add(row.path(field).asString()));
		return values;
	}

	private static List<String> fields(JsonNode problem) {
		List<String> fields = new ArrayList<>();
		problem.path("errors").forEach(error -> fields.add(error.path("field").asString()));
		return fields;
	}

}
