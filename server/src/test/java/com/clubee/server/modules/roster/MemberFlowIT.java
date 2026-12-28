package com.clubee.server.modules.roster;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class MemberFlowIT extends RosterFlow {

	@Test
	void contactsAndStudentIdsFollowTheViewersScope() throws Exception {
		Club club = newClub();
		collectStudentIds(club);
		Department media = department(club, "Truyền thông");
		Department logistics = department(club, "Hậu cần");
		Session head = member(club, "head", "Đỗ Trưởng Ban", media, MemberStatus.ACTIVE);
		Session inside = member(club, "inside", "Nguyễn Văn An", media, MemberStatus.PROBATION);
		Session outside = member(club, "outside", "Trần Thị Bình", logistics, MemberStatus.ON_LEAVE);
		Session stranger = person(club, "stranger", "Hoàng Người Ngoài");
		assign(club, "DEPARTMENT_HEAD", head, media.id());

		JsonNode byPresident = expect(200, club.president().get(club.path("/members")));
		assertThat(names(byPresident)).containsExactly("Đỗ Trưởng Ban", "Lê Chủ Nhiệm", "Nguyễn Văn An", "Trần Thị Bình");
		JsonNode seen = rowOf(byPresident, "Trần Thị Bình");
		assertThat(seen.path("contact").path("email").asString()).isEqualTo(outside.email);
		assertThat(seen.path("studentId").asString()).isEqualTo(StudentFixtures.studentIdOf(outside.email));
		assertThat(seen.path("className").asString()).isEqualTo(StudentFixtures.CLASS_NAME);
		assertThat(texts(rowOf(byPresident, "Đỗ Trưởng Ban").path("positionTitles"))).containsExactly("Trưởng ban Truyền thông");

		JsonNode byHead = expect(200, head.get(club.path("/members")));
		assertThat(rowOf(byHead, "Nguyễn Văn An").path("contact").path("email").asString()).isEqualTo(inside.email);
		assertThat(rowOf(byHead, "Nguyễn Văn An").path("studentId").isNull()).isFalse();
		assertThat(rowOf(byHead, "Trần Thị Bình").path("contact").isNull()).isTrue();
		assertThat(rowOf(byHead, "Trần Thị Bình").path("studentId").isNull()).isTrue();
		assertThat(names(expect(200, head.get(club.path("/members?q=" + outside.email))))).isEmpty();
		assertThat(names(expect(200, head.get(club.path("/members?q=" + inside.email))))).containsExactly("Nguyễn Văn An");

		JsonNode byMember = expect(200, inside.get(club.path("/members")));
		byMember.path("content").forEach(row -> {
			assertThat(row.path("contact").isNull()).isTrue();
			assertThat(row.path("studentId").isNull()).isTrue();
			assertThat(row.path("facultyName").isNull()).isTrue();
		});
		assertThat(code(403, stranger.get(club.path("/members")))).isEqualTo("NOT_A_MEMBER");
		assertThat(code(403, stranger.get(club.path("/members/facets")))).isEqualTo("NOT_A_MEMBER");
	}

	@Test
	void listIsFilteredAndPaged() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Department logistics = department(club, "Hậu cần");
		Session head = member(club, "head", "Đỗ Trưởng Ban", media, MemberStatus.ACTIVE);
		member(club, "an", "Nguyễn Văn An", media, MemberStatus.PROBATION);
		member(club, "binh", "Trần Thị Bình", logistics, MemberStatus.ON_LEAVE);
		Session former = person(club, "cu", "Vũ Người Cũ");
		enrollFormer(club, former, logistics, 90, 30, MembershipExit.RESIGNED, "Bận học kỳ cuối.");
		assign(club, "DEPARTMENT_HEAD", head, media.id());
		Session viewer = club.president();

		assertThat(names(expect(200, viewer.get(club.path("/members?status=PROBATION&status=ON_LEAVE")))))
			.containsExactly("Nguyễn Văn An", "Trần Thị Bình");
		assertThat(names(expect(200, viewer.get(club.path("/members?status=LEFT"))))).containsExactly("Vũ Người Cũ");
		assertThat(names(expect(200, viewer.get(club.path("/members?departmentId=" + media.id())))))
			.containsExactly("Đỗ Trưởng Ban", "Nguyễn Văn An");
		assertThat(names(expect(200, viewer.get(club.path("/members?role=PRESIDENT"))))).containsExactly("Lê Chủ Nhiệm");
		assertThat(names(expect(200, viewer.get(club.path("/members?role=NONE")))))
			.containsExactly("Nguyễn Văn An", "Trần Thị Bình");
		assertThat(names(expect(200, viewer.get(club.path("/members?q=tran%20thi%20binh"))))).containsExactly("Trần Thị Bình");
		assertThat(names(expect(200, viewer.get(club.path("/members?joinYear=1999"))))).isEmpty();

		JsonNode second = expect(200, viewer.get(club.path("/members?page=1&size=3")));
		assertThat(names(second)).containsExactly("Trần Thị Bình");
		assertThat(second.path("totalElements").asInt()).isEqualTo(4);
		assertThat(second.path("totalPages").asInt()).isEqualTo(2);

		JsonNode facets = expect(200, head.get(club.path("/members/facets")));
		assertThat(facets.path("departments").get(0).path("name").asString()).isEqualTo("Hậu cần");
		assertThat(facets.path("departments").get(0).path("closed").asBoolean()).isFalse();
		assertThat(texts(facets.path("joinYears"))).contains(String.valueOf(TODAY.minusDays(60).getYear()));
	}

	@Test
	void detailHidesBoardFieldsFromOrdinaryMembers() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session viewer = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		Session former = person(club, "cu", "Vũ Người Cũ");
		enrollFormer(club, former, media, 90, 30, MembershipExit.REMOVED, "Vắng nhiều buổi không báo.");
		enroll(club, former, media, MemberStatus.PROBATION, 10);
		Session waiting = person(club, "cho", "Phạm Chờ Duyệt");
		enrollPending(club, waiting);
		String member = club.path("/members/" + membershipOf(club, former));

		JsonNode board = expect(200, club.president().get(member));
		assertThat(board.path("history").size()).isEqualTo(2);
		assertThat(board.path("history").get(0).path("toStatus").asString()).isEqualTo("PROBATION");
		assertThat(board.path("history").get(0).path("actor").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(board.path("pastMemberships").get(0).path("exitKind").asString()).isEqualTo("REMOVED");
		assertThat(board.path("pastMemberships").get(0).path("departmentName").asString()).isEqualTo("Truyền thông");
		assertThat(board.path("departmentHistory").get(0).path("fromOn").asString())
			.isEqualTo(TODAY.minusDays(10).toString());
		assertThat(board.path("backlogCount").asInt()).isZero();
		assertThat(texts(board.path("allowedActions"))).containsExactly("CONFIRM", "REMOVE", "EDIT_INFO", "TRANSFER_DEPARTMENT");

		JsonNode plain = expect(200, viewer.get(member));
		for (String hidden : List.of("leftOn", "exitKind", "leaveReason", "internalNote", "infoHistory", "history",
			"pastMemberships", "departmentHistory", "backlogCount", "contact")) {
			assertThat(plain.path(hidden).isNull()).as(hidden).isTrue();
		}
		assertThat(plain.path("allowedActions").size()).isZero();
		assertThat(code(404, club.president().get(club.path("/members/" + membershipOf(club, waiting)))))
			.isEqualTo("MEMBER_NOT_FOUND");
		assertThat(code(404, club.president().get(club.path("/members/khong-co")))).isEqualTo("MEMBER_NOT_FOUND");
		assertThat(code(403, waiting.get(member))).isEqualTo("NOT_A_MEMBER");
	}

	@Test
	void infoIsUpdatedWithHistoryAndRankRules() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session deputy = member(club, "pho", "Đỗ Phó Nhiệm", media, MemberStatus.ACTIVE);
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.ACTIVE);
		assign(club, "VICE_PRESIDENT", deputy, club.id());
		String member = club.path("/members/" + membershipOf(club, an));
		LocalDate joinedOn = TODAY.minusDays(60);

		assertThat(code(403, an.send("PATCH", member, info("Trưởng nhóm", null, joinedOn, 0)))).isEqualTo("FORBIDDEN");
		JsonNode missing = expect(400, deputy.send("PATCH", member, "{\"displayTitle\": \"Trưởng nhóm\", \"version\": 0}"));
		assertThat(fields(missing)).containsExactly("internalNote", "joinedOn");
		assertThat(fields(expect(400, deputy.send("PATCH", member, info("a".repeat(61), null, TODAY.plusDays(1), 0)))))
			.containsExactly("displayTitle", "joinedOn");
		assertThat(fields(expect(400, deputy.send("PATCH", member, info(null, null, TODAY.minusDays(500), 0)))))
			.containsExactly("joinedOn");

		JsonNode saved = expect(200, deputy.send("PATCH", member, info("  Trưởng nhóm ", "Cần theo dõi thêm", joinedOn.plusDays(1), 0)));
		assertThat(saved.path("displayTitle").asString()).isEqualTo("Trưởng nhóm");
		assertThat(saved.path("internalNote").asString()).isEqualTo("Cần theo dõi thêm");
		assertThat(saved.path("version").asLong()).isEqualTo(1);
		List<String> changed = new ArrayList<>();
		saved.path("infoHistory").forEach(change -> changed.add(change.path("field").asString()));
		assertThat(changed).containsExactlyInAnyOrder("displayTitle", "internalNote", "joinedOn");

		assertThat(expect(200, deputy.send("PATCH", member, info("Trưởng nhóm", "Cần theo dõi thêm", joinedOn.plusDays(1), 1)))
			.path("version").asLong()).isEqualTo(1);
		assertThat(code(409, deputy.send("PATCH", member, info(null, null, joinedOn, 0)))).isEqualTo("VERSION_CONFLICT");
		assertThat(auditCount(club, "UPDATE_MEMBER_INFO")).isEqualTo(1);

		String president = club.path("/members/" + membershipOf(club, club.president()));
		JsonNode blocked = expect(403, deputy.send("PATCH", president, info("Sếp", null, TODAY, 0)));
		assertThat(blocked.path("code").asString()).isEqualTo("LEVEL_TOO_HIGH");
		assertThat(fields(expect(400, club.president().send("PATCH",
			club.path("/members/" + membershipOf(club, deputy)), info(null, null, TODAY.plusDays(1), 0)))))
			.containsExactly("joinedOn");

		Session former = person(club, "cu", "Vũ Người Cũ");
		enrollFormer(club, former, media, 90, 30, MembershipExit.RESIGNED, "Bận học kỳ cuối.");
		assertThat(code(422, club.president().send("PATCH", club.path("/members/" + membershipOf(club, former)),
			info("Cựu thành viên", null, TODAY.minusDays(90), 0)))).isEqualTo("MEMBER_LEFT");
	}

	@Test
	void joinedOnStaysBetweenThePreviousExitAndTheFirstPosition() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session returning = person(club, "cu", "Vũ Người Cũ");
		enrollFormer(club, returning, media, 90, 30, MembershipExit.RESIGNED, "Bận học kỳ cuối.");
		enroll(club, returning, media, MemberStatus.ACTIVE, 10);
		String member = club.path("/members/" + membershipOf(club, returning));
		assertThat(message(expect(400, club.president().send("PATCH", member, info(null, null, TODAY.minusDays(31), 0)))))
			.startsWith("Ngày gia nhập phải từ ngày rời CLB lần trước");
		assertThat(expect(200, club.president().send("PATCH", member, info(null, null, TODAY.minusDays(30), 0)))
			.path("joinedOn").asString()).isEqualTo(TODAY.minusDays(30).toString());

		jdbc.update("update term set start_on = ? where club_id = ?", TODAY.minusDays(20), club.uuid());
		assign(club, "VICE_PRESIDENT", returning, club.id());
		jdbc.update("update position_assignment set start_on = ? where club_id = ? and account_id = ?",
			TODAY.minusDays(5), club.uuid(), accountId(returning));
		assertThat(message(expect(400, club.president().send("PATCH", member, info(null, null, TODAY.minusDays(4), 1)))))
			.startsWith("Ngày gia nhập không được sau ngày bắt đầu chức vụ đầu tiên");
		assertThat(code(409, club.president().send("PATCH", member,
			"{\"displayTitle\": null, \"internalNote\": null, \"joinedOn\": \"%s\", \"version\": 99999999999999999999}"
				.formatted(TODAY)))).isEqualTo("VERSION_CONFLICT");
	}

	@Test
	void exportUsesTheSameFiltersAndLeavesATrace() throws Exception {
		Club club = newClub();
		Department media = department(club, "Truyền thông");
		Session an = member(club, "an", "Nguyễn Văn An", media, MemberStatus.PROBATION);

		assertThat(code(403, an.get(club.path("/members/export?format=xlsx")))).isEqualTo("FORBIDDEN");
		assertThat(fields(expect(400, club.president().get(club.path("/members/export?format=pdf")))))
			.containsExactly("format");
		HttpResponse<byte[]> file = club.president().download(club.path("/members/export?format=xlsx&status=PROBATION"));

		assertThat(file.statusCode()).isEqualTo(200);
		assertThat(file.headers().firstValue("Content-Disposition").orElseThrow()).contains("thanh-vien-ct-" + TODAY);
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.body()))) {
			var sheet = workbook.getSheetAt(0);
			List<String> header = new ArrayList<>();
			sheet.getRow(3).forEach(cell -> header.add(cell.getStringCellValue()));
			assertThat(header).containsExactly("Họ tên", "Trạng thái", "Ban", "Ngày vào", "Email");
			assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("Nguyễn Văn An");
			assertThat(sheet.getLastRowNum()).isEqualTo(4);
		}
		assertThat(jdbc.queryForObject("""
			select after_data ->> 'filters' from audit_log where club_id = ? and action = 'EXPORT_MEMBERS'
			""", String.class, club.uuid())).isEqualTo("Thử việc");
	}

	private void enrollPending(Club club, Session session) {
		memberships.createIfMissing(new com.clubee.server.modules.member.api.MembershipSeed(club.uuid(),
			accountId(session), MemberStatus.PENDING, null, null, null, null, "Mình muốn tham gia sinh hoạt.", null, null,
			null, null, null, null));
	}

	private int auditCount(Club club, String action) {
		return jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = ?", Integer.class,
			club.uuid(), action);
	}

	private static String info(String displayTitle, String internalNote, LocalDate joinedOn, long version) {
		return "{\"displayTitle\": %s, \"internalNote\": %s, \"joinedOn\": \"%s\", \"version\": %d}".formatted(
			displayTitle == null ? "null" : "\"" + displayTitle + "\"",
			internalNote == null ? "null" : "\"" + internalNote + "\"", joinedOn, version);
	}

	private static List<String> fields(JsonNode problem) {
		List<String> fields = new ArrayList<>();
		problem.path("errors").forEach(error -> fields.add(error.path("field").asString()));
		return fields;
	}

	private static String message(JsonNode problem) {
		return problem.path("errors").get(0).path("message").asString();
	}

	private static JsonNode rowOf(JsonNode page, String fullName) {
		for (JsonNode row : page.path("content")) {
			if (row.path("person").path("fullName").asString().equals(fullName)) {
				return row;
			}
		}
		throw new AssertionError("Missing row: " + fullName);
	}

}
