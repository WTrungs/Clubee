package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApplicationFlowIT extends RecruitmentFlow {
    private static final List<String> ROUNDS = List.of("Lọc đơn", "Phỏng vấn");

    @Test
    void oneApplicationPerPersonAndWithdrawalIsFinal() throws Exception {
        var club = newClub();
        collectStudentIds(club, true);
        var music = department(club, "Chuyên môn");
        var media = department(club, "Truyền thông");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2), new Quota(media, 1));
        var applicant = person(club, "tam", "Vũ Minh Tâm");

        var before = expect(200, applicant.get("/recruitments/" + drive.id()));
        assertThat(before.path("status").asString()).isEqualTo("OPEN");
        assertThat(before.path("applyBlocker").isNull()).isTrue();
        assertThat(before.path("collectsStudentId").asBoolean()).isTrue();
        var open = expect(200, applicant.get("/recruitments/open?q=tuyen%20" + club.marker())).path("content");
        assertThat(texts(open, "id")).containsExactly(drive.id());
        assertThat(texts(open.path(0).path("departments"), "name")).containsExactly("Chuyên môn", "Truyền thông");

        var mine = expect(201, submit(drive, applicant, music, media));
        assertThat(mine.path("status").asString()).isEqualTo("SUBMITTED");
        assertThat(texts(mine.path("allowedActions"))).contains("WITHDRAW");
        assertThat(mine.path("studentId").asString()).isEqualTo(StudentFixtures.studentIdOf(applicant.email));
        assertThat(texts(mine.path("choices"), "departmentName")).containsExactly("Chuyên môn", "Truyền thông");
        assertThat(code(409, submit(drive, applicant, music))).isEqualTo("ALREADY_APPLIED");

        var withdrawal = "/me/applications/" + mine.path("id").asString() + "/withdrawal";
        assertThat(code(409, applicant.send("POST", withdrawal, "{\"version\": 9}"))).isEqualTo("VERSION_CONFLICT");
        assertThat(code(404, person(club, "other", "Người Khác").send("POST", withdrawal, "{\"version\": 0}"))).isEqualTo("APPLICATION_NOT_FOUND");
        assertThat(statusOf(mine.path("id").asString())).isEqualTo("SUBMITTED");
        var withdrawn = expect(200, applicant.send("POST", withdrawal, "{\"version\": %d}".formatted(mine.path("version").asLong())));
        assertThat(withdrawn.path("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(withdrawn.path("allowedActions")).isEmpty();
        assertThat(code(422, applicant.send("POST", withdrawal, "{\"version\": %d}".formatted(withdrawn.path("version").asLong()))))
            .isEqualTo("APPLICATION_NOT_WITHDRAWABLE");
        assertThat(code(409, submit(drive, applicant, music))).isEqualTo("ALREADY_APPLIED");
        assertThat(texts(expect(200, applicant.get("/me/applications")), "status")).containsExactly("WITHDRAWN");
        assertThat(recruitment(drive).path("applicationCount").asLong()).isZero();
    }

    @Test
    void submittingTwiceAtOnceKeepsOneApplication() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var applicant = person(club, "tam", "Vũ Minh Tâm");
        assertThat(together(() -> submit(drive, applicant, music), () -> submit(drive, applicant, music))).containsExactlyInAnyOrder(201, 409);
        assertThat(count("select count(*) from recruitment_application where recruitment_id = ?", drive.uuid())).isEqualTo(1);
    }

    @Test
    void refusesCurrentMembersButAcceptsFormerOnes() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        for (var status : List.of(MemberStatus.PENDING, MemberStatus.PROBATION, MemberStatus.ON_LEAVE)) {
            var current = member(club, "m" + status.ordinal(), "Người Trong CLB", status == MemberStatus.PENDING ? null : music, status);
            assertThat(expect(200, current.get("/recruitments/" + drive.id())).path("applyBlocker").asString()).contains("đang là thành viên");
            assertThat(code(422, submit(drive, current, music))).isEqualTo("ALREADY_MEMBER");
        }
        var former = person(club, "former", "Người Đã Rời");
        enrollFormer(club, former, music, MembershipExit.RESIGNED, "Bận học.");
        apply(drive, former, music);
        assertThat(count("select count(*) from recruitment_application where recruitment_id = ?", drive.uuid())).isEqualTo(1);
    }

    @Test
    void checksTimeProfileClubAndFieldsWithoutSaving() throws Exception {
        var club = newClub();
        collectStudentIds(club, true);
        var music = department(club, "Chuyên môn");
        var design = department(club, "Thiết kế");
        var drive = drive(club, ROUNDS, List.of(), new Quota(music, 2));
        var applicant = person(club, "tam", "Vũ Minh Tâm");
        assertThat(code(404, applicant.get("/recruitments/" + drive.id()))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(code(404, submit(drive, applicant, music))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(expect(200, club.president().get("/recruitments/" + drive.id())).path("status").asString()).isEqualTo("UPCOMING");

        opened(drive);
        var invalid = expect(400, applicant.send("POST", "/recruitments/" + drive.id() + "/applications", """
            {"choices": ["%s"], "answers": []}
            """.formatted(design.id())));
        assertThat(invalid.path("detail").asString()).isEqualTo("Đơn chưa hợp lệ.");
        assertThat(texts(invalid.path("errors"), "field")).containsExactly("choices", "answers[0].text");
        jdbc.update("update account set faculty_id = null, student_id = null, class_name = null where id = ?", accountId(applicant));
        assertThat(code(422, submit(drive, applicant, music))).isEqualTo("STUDENT_INFO_MISSING");
        collectStudentIds(club, false);

        deadlinePassed(drive);
        assertThat(code(422, submit(drive, applicant, music))).isEqualTo("RECRUITMENT_NOT_OPEN");
        assertThat(code(404, applicant.get("/recruitments/" + drive.id()))).isEqualTo("RECRUITMENT_NOT_FOUND");
        opened(drive);
        dissolve(club);
        assertThat(code(422, submit(drive, applicant, music))).isEqualTo("CLUB_DISSOLVED");
        assertThat(expect(200, applicant.get("/recruitments/open?q=" + club.marker())).path("content")).isEmpty();
        assertThat(code(404, applicant.get("/recruitments/" + UUID.randomUUID()))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(count("select count(*) from recruitment_application where recruitment_id = ?", drive.uuid())).isZero();
    }

    @Test
    void withdrawalStaysPossibleAfterDissolutionButNotAfterTheDeadline() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var early = person(club, "early", "Người Rút Sớm");
        var late = person(club, "late", "Người Rút Muộn");
        var earlyId = apply(drive, early, music);
        var lateId = apply(drive, late, music);
        dissolve(club);
        expect(200, early.send("POST", "/me/applications/" + earlyId + "/withdrawal", "{\"version\": 0}"));
        deadlinePassed(drive);
        assertThat(code(422, late.send("POST", "/me/applications/" + lateId + "/withdrawal", "{\"version\": 0}"))).isEqualTo("APPLICATION_NOT_WITHDRAWABLE");
        assertThat(statusOf(lateId)).isEqualTo("SUBMITTED");
    }

    @Test
    void boardReadsApplicationsWithFiltersAndNobodyElseDoes() throws Exception {
        var club = newClub();
        collectStudentIds(club, true);
        var music = department(club, "Chuyên môn");
        var media = department(club, "Truyền thông");
        var judge = member(club, "judge", "Phạm Giám Khảo", music, MemberStatus.ACTIVE);
        var plain = member(club, "plain", "Trần Thành Viên", music, MemberStatus.PROBATION);
        var drive = openDrive(club, ROUNDS, List.of(judge), new Quota(music, 2), new Quota(media, 1));
        var tu = person(club, "tu", "Phan Thanh Tú");
        var tuId = apply(drive, tu, music, media);
        apply(drive, person(club, "dat", "Lý Quốc Đạt"), music);
        jdbc.update("update account set full_name = 'Tên Đã Đổi' where id = ?", accountId(tu));

        var all = expect(200, club.president().get(drive.path("/applications")));
        assertThat(all.path("size").asInt()).isEqualTo(50);
        assertThat(texts(all.path("content"), "applicant", "fullName")).containsExactly("Phan Thanh Tú", "Lý Quốc Đạt");
        assertThat(texts(all.path("content"), "currentRoundId")).containsOnly(drive.roundIds().getFirst());
        assertThat(texts(expect(200, club.president().get(drive.path("/applications?departmentId=" + media.id()))).path("content"), "id")).containsExactly(tuId);
        assertThat(texts(expect(200, club.president().get(drive.path("/applications?q=dat"))).path("content"), "applicant", "fullName"))
            .containsExactly("Lý Quốc Đạt");
        assertThat(expect(200, club.president().get(drive.path("/applications?status=WITHDRAWN"))).path("content")).isEmpty();
        assertThat(code(400, club.president().get(drive.path("/applications?status=UNKNOWN")))).isEqualTo("VALIDATION");

        var detail = expect(200, club.president().get(drive.path("/applications/" + tuId)));
        assertThat(texts(detail.path("answers"), "question")).containsExactly(QUESTION);
        assertThat(detail.path("studentId").asString()).isEqualTo(StudentFixtures.studentIdOf(tu.email));
        assertThat(detail.path("history").path("applications")).isEmpty();
        assertThat(detail.toString()).doesNotContain(tu.email);
        assertThat(code(404, club.president().get(drive.path("/applications/" + UUID.randomUUID())))).isEqualTo("APPLICATION_NOT_FOUND");
        assertThat(recruitment(drive).path("applicationCount").asLong()).isEqualTo(2);

        for (var viewer : List.of(judge, plain)) {
            assertThat(code(403, viewer.get(drive.path("/applications")))).isEqualTo("FORBIDDEN");
            assertThat(code(403, viewer.get(drive.path("/applications/" + tuId)))).isEqualTo("FORBIDDEN");
        }
        assertThat(code(403, tu.get(drive.path("/applications")))).isEqualTo("NOT_A_MEMBER");
        var other = newClub();
        assertThat(code(403, other.president().get(drive.path("/applications")))).isEqualTo("NOT_A_MEMBER");
        assertThat(code(404, other.president().get(drive.pathIn(other, "/applications")))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(code(404, other.president().get(drive.pathIn(other, "/applications/" + tuId)))).isEqualTo("APPLICATION_NOT_FOUND");
    }

    @Test
    void earlyCloseWorksOverHttpOnlyBeforeAnyApplication() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var plain = member(club, "plain", "Trần Thành Viên", music, MemberStatus.ACTIVE);
        var empty = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var used = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        apply(used, person(club, "tu", "Phan Thanh Tú"), music);
        var body = "{\"action\": \"EARLY_CLOSE\", \"version\": 0, \"reason\": \"Đổi kế hoạch tuyển.\"}";
        assertThat(code(422, club.president().send("POST", used.path("/transitions"), body))).isEqualTo("RECRUITMENT_HAS_APPLICATIONS");
        assertThat(code(403, plain.send("POST", empty.path("/transitions"), body))).isEqualTo("FORBIDDEN");
        var shortReason = body.replace("Đổi kế hoạch tuyển.", "abc");
        assertThat(code(403, person(club, "outsider", "Người Ngoài").send("POST", empty.path("/transitions"), shortReason))).isEqualTo("NOT_A_MEMBER");
        assertThat(code(409, club.president().send("POST", empty.path("/transitions"), shortReason.replace("\"version\": 0", "\"version\": 7"))))
            .isEqualTo("VERSION_CONFLICT");
        assertThat(texts(expect(400, club.president().send("POST", empty.path("/transitions"), shortReason)).path("errors"), "message"))
            .containsExactly("Lý do từ 5 đến 500 ký tự.");
        var other = newClub();
        assertThat(code(404, other.president().send("POST", empty.pathIn(other, "/transitions"), body))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(recruitment(empty).path("status").asString()).isEqualTo("OPEN");
        var closed = expect(200, club.president().send("POST", empty.path("/transitions"), body));
        assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
        assertThat(count("select count(*) from audit_log where object_id = ? and action = 'EARLY_CLOSE_RECRUITMENT'", empty.id())).isEqualTo(1);
    }

    @Test
    void systemAdministratorsCannotApply() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var admin = person(club, "admin", "Quản Trị Hệ Thống");
        jdbc.update("update account set account_type = 'ADMIN' where id = ?", accountId(admin));
        expect(200, admin.send("POST", "/auth/login", "{\"email\": \"%s\", \"password\": \"matkhau123\"}".formatted(admin.email)));
        assertThat(code(403, submit(drive, admin, music))).isEqualTo("ADMIN_ACCOUNT");
        assertThat(count("select count(*) from recruitment_application where recruitment_id = ?", drive.uuid())).isZero();
    }

    @Test
    void publicPagesListOpenRecruitments() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var visitor = person(club, "visitor", "Khách Xem");
        for (var path : List.of("/public/activities", "/me/open-activities")) {
            assertThat(expect(200, visitor.get(path + "?type=RECRUITMENT&q=" + club.marker())).path("content").toString()).contains(drive.id(), "Chuyên môn");
        }
        deadlinePassed(drive);
        assertThat(expect(200, visitor.get("/public/activities?type=RECRUITMENT&q=" + club.marker())).path("content")).isEmpty();
    }

    private String statusOf(String applicationId) {
        return jdbc.queryForObject("select status from recruitment_application where id = ?", String.class, UUID.fromString(applicationId));
    }
}
