package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.recruitment.service.AdmissionExpiryScheduler;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;

class ResultFlowIT extends RecruitmentFlow {
    private static final List<String> ROUNDS = List.of("Lọc đơn", "Phỏng vấn");

    @Autowired AdmissionExpiryScheduler scheduler;

    @Test
    void applicantGoesFromApplyingToBeingAMember() throws Exception {
        var club = newClub();
        collectStudentIds(club, true);
        var music = department(club, "Chuyên môn");
        var judge = member(club, "judge", "Phạm Giám Khảo", music, MemberStatus.ACTIVE);
        var drive = openDrive(club, ROUNDS, List.of(judge), new Quota(music, 1));
        var applicant = person(club, "tu", "Phan Thanh Tú");
        var id = apply(drive, applicant, music);
        var round = drive.path("/applications/" + id + "/rounds/" + drive.roundIds().getFirst());
        expect(200, judge.send("PUT", round + "/conflict-declaration", "{\"related\": false, \"note\": \"\"}"));
        assertThat(expect(200, judge.send("PUT", round + "/my-scorecard", """
            {"scores": [{"criterionId": "general", "score": 88}], "comment": "", "conclusion": "PASS", "version": null}
            """)).path("percent").asInt()).isEqualTo(88);
        pass(drive, id, 0, 88);
        var start = Instant.now().plusSeconds(86400);
        var slot = expect(201, club.president().send("POST", drive.path("/interview-slots"), """
            {"roundId": "%s", "startsAt": "%s", "endsAt": "%s", "location": "Phòng A101", "capacity": 1, "judgeIds": ["%s"]}
            """.formatted(drive.roundIds().get(1), start, start.plusSeconds(1800), accountId(judge)))).path("id").asString();
        expect(200, applicant.send("PUT", "/me/applications/" + id + "/interview-booking", "{\"slotId\": \"" + slot + "\"}"));
        pass(drive, id, 1, 90);
        deadlinePassed(drive);
        assertThat(finalizeAsProposed(drive, 7).path("status").asString()).isEqualTo("RESULTS");
        assertThat(code(422, judge.send("PUT", round + "/conflict-declaration", "{\"related\": false, \"note\": \"\"}"))).isEqualTo("RECRUITMENT_FINALIZED");
        assertThat(code(422, club.president().send("PUT", round, "{\"result\": \"FAIL\", \"score\": null, \"note\": \"\", \"version\": "
            + count("select version from recruitment_application where id = ?", UUID.fromString(id)) + "}"))).isEqualTo("RECRUITMENT_FINALIZED");

        var mine = expect(200, applicant.get("/me/applications")).path(0);
        assertThat(texts(mine.path("allowedActions"))).containsExactly("RESPOND");
        assertThat(mine.path("outcome").path("departmentName").asString()).isEqualTo("Chuyên môn");
        assertThat(expect(200, respond(applicant, mine, "ACCEPT")).path("status").asString()).isEqualTo("ACCEPTED");
        assertThat(memberOf(club, applicant)).isEqualTo("PROBATION " + music.id());
        var club1 = expect(200, applicant.get(club.path("")));
        assertThat(club1.path("name").asString()).contains(club.marker());
        assertThat(jdbc.queryForList("select coalesce(from_status, 'NONE') || ' ' || to_status || ' ' || reason from membership_status_change where club_id = ? and account_id = ?",
            String.class, club.uuid(), accountId(applicant))).containsExactly("NONE PROBATION Trúng tuyển Tuyển thành viên K" + club.marker() + ".");
        assertThat(count("select count(*) from membership_department_stint s join membership m on m.id = s.membership_id where m.account_id = ?", accountId(applicant))).isEqualTo(1);
        assertThat(statusAudits(applicant)).isEqualTo(1);
        assertThat(inbox(club.president(), "Phan Thanh Tú đã nhận kết quả%")).isEqualTo(1);

        var closing = recruitment(drive);
        var closed = expect(200, club.president().send("POST", drive.path("/closure"), version(closing)));
        assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
        assertThat(texts(closed.path("allowedActions"))).containsExactly("VIEW_APPLICATIONS");
        assertThat(code(403, judge.get(drive.path("/judging")))).isEqualTo("NOT_A_JUDGE");
        assertThat(jdbc.queryForList("select action from audit_log where object_id = ? and action in ('FINALIZE_RECRUITMENT', 'CLOSE_RECRUITMENT') order by seq",
            String.class, drive.id())).containsExactly("FINALIZE_RECRUITMENT", "CLOSE_RECRUITMENT");
        assertThat(jdbc.queryForList("select after_data::text from audit_log where object_id = ?", String.class, drive.id()).toString())
            .doesNotContain("Phan Thanh Tú", "Muốn học cùng mọi người");
    }

    @Test
    void proposalRanksPeopleAndFinalizingTellsEveryone() throws Exception {
        var stage = stage();
        var proposal = proposal(stage.drive());
        assertThat(texts(proposal.path("rows"), "decision")).containsExactly("ADMITTED", "RESERVE", "ADMITTED", "NOT_ADMITTED");
        assertThat(texts(proposal.path("rows"), "application", "applicant", "fullName")).containsExactly("Phan Thanh Tú", "Vũ Minh Tâm", "Lý Quốc Đạt", "Đỗ Hải Yến");
        assertThat(proposal.path("defaultResponseDays").asInt()).isEqualTo(7);
        var saved = finalizeAsProposed(stage.drive(), 5);
        assertThat(saved.path("responseDays").asInt()).isEqualTo(5);
        assertThat(texts(saved.path("allowedActions"))).containsExactly("ASSIGN_JUDGES", "VIEW_APPLICATIONS", "CALL_RESERVE", "CLOSE");
        assertThat(texts(saved.path("departmentResults"), "pending")).containsExactly("1", "1");
        assertThat(saved.path("version").asLong()).isGreaterThan(proposal.path("version").asLong());

        assertThat(noticeTo(stage.tu(), "%: Trúng tuyển")).matches("Bạn trúng tuyển vào ban Chuyên môn\\. Nhận kết quả trước \\d{2}:\\d{2} \\d{2}/\\d{2}/\\d{4}\\.");
        assertThat(noticeTo(stage.tam(), "%: Dự bị")).isEqualTo("Bạn ở danh sách dự bị của ban Chuyên môn, thứ tự 1. CLB sẽ báo nếu có chỗ.");
        assertThat(noticeTo(stage.yen(), "%: Chưa trúng tuyển")).isEqualTo("Cảm ơn bạn đã ứng tuyển. Lần này bạn chưa trúng tuyển.");
        assertThat(outcomeNames(stage.drive(), "ADMITTED")).containsExactly("Phan Thanh Tú", "Lý Quốc Đạt");
        assertThat(outcomeNames(stage.drive(), "RESERVE")).containsExactly("Vũ Minh Tâm");
        assertThat(outcomeNames(stage.drive(), "NOT_ADMITTED")).containsExactly("Đỗ Hải Yến");
        assertThat(code(400, stage.president().get(stage.drive().path("/applications?outcome=MAYBE")))).isEqualTo("VALIDATION");

        assertThat(code(422, finalizeWith(stage, stage.president(), decisions(proposal), 7, saved.path("version").asLong()))).isEqualTo("RECRUITMENT_FINALIZED");
        assertThat(code(422, stage.president().send("PATCH", stage.drive().path(""), "{\"name\": \"Tên khác\", \"version\": " + saved.path("version").asLong() + "}")))
            .isEqualTo("RECRUITMENT_FINALIZED");
        expect(200, stage.president().send("PATCH", stage.drive().path(""), "{\"judgeIds\": [\"" + accountId(stage.member()) + "\"], \"version\": "
            + saved.path("version").asLong() + "}"));
        assertThat(expect(200, stage.member().get(stage.drive().path(""))).path("departmentResults")).isEmpty();
    }

    @Test
    void finalizingChecksInOrderAndKeepsDataWhenRefused() throws Exception {
        var stage = stage();
        var drive = stage.drive();
        var proposal = proposal(drive);
        long version = proposal.path("version").asLong();
        var rows = decisions(proposal);
        assertThat(code(403, finalizeWith(stage, stage.member(), rows, 7, version))).isEqualTo("FORBIDDEN");
        assertThat(code(403, stage.member().get(drive.path("/result-proposal")))).isEqualTo("FORBIDDEN");
        assertThat(code(403, finalizeWith(stage, stage.tu(), rows, 7, version))).isEqualTo("NOT_A_MEMBER");
        var other = newClub();
        assertThat(code(404, other.president().send("POST", drive.pathIn(other, "/finalization"), finalizeBody(rows, 7, version)))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(code(404, other.president().get(drive.pathIn(other, "/result-proposal")))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(code(404, other.president().send("POST", drive.pathIn(other, "/closure"), "{\"version\": 0}"))).isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(code(404, other.president().send("POST", drive.pathIn(other, "/reserve-calls"), "{\"departmentId\": \"" + stage.music().id() + "\", \"version\": 0}")))
            .isEqualTo("RECRUITMENT_NOT_FOUND");
        assertThat(code(409, finalizeWith(stage, stage.president(), rows, 7, 99))).isEqualTo("VERSION_CONFLICT");
        opened(drive);
        assertThat(code(422, finalizeWith(stage, stage.president(), rows, 7, version))).isEqualTo("RECRUITMENT_STILL_OPEN");
        deadlinePassed(drive);
        var over = expect(422, finalizeWith(stage, stage.president(), rows.replace("\"RESERVE\"", "\"ADMITTED\""), 0, version));
        assertThat(over.path("code").asString()).isEqualTo("QUOTA_EXCEEDED");
        assertThat(over.path("detail").asString()).isEqualTo("Số trúng tuyển vượt chỉ tiêu ở ban Chuyên môn.");
        assertThat(texts(expect(400, finalizeWith(stage, stage.president(), "", 0, version)).path("errors"), "field")).containsExactly("decisions", "responseDays");
        assertThat(count("select count(*) from recruitment_application where recruitment_id = ? and outcome_department_id is not null", drive.uuid())).isZero();
        assertThat(count("select version from recruitment where id = ?", drive.uuid())).isEqualTo(version);

        assertThat(together(() -> finalizeWith(stage, stage.president(), rows, 7, version), () -> finalizeWith(stage, stage.president(), rows, 7, version)))
            .containsExactlyInAnyOrder(200, 409);
        assertThat(inbox(stage.tu(), "%: Trúng tuyển")).isEqualTo(1);

        var waiting = openDrive(drive.club(), ROUNDS, List.of(), new Quota(stage.music(), 1));
        apply(waiting, stage.yen(), stage.music());
        deadlinePassed(waiting);
        var blocked = proposal(waiting);
        assertThat(texts(blocked.path("blockers"))).containsExactly("Còn 1 đơn chưa xét xong các vòng.");
        assertThat(code(422, stage.president().send("POST", waiting.path("/finalization"), finalizeBody(decisions(blocked), 7, blocked.path("version").asLong()))))
            .isEqualTo("ROUNDS_INCOMPLETE");
    }

    @Test
    void acceptingTwiceAtOnceCreatesOneMembership() throws Exception {
        var stage = stage();
        finalizeAsProposed(stage.drive(), 7);
        var mine = expect(200, stage.tu().get("/me/applications")).path(0);
        assertThat(together(() -> respond(stage.tu(), mine, "ACCEPT"), () -> respond(stage.tu(), mine, "ACCEPT"))).containsExactlyInAnyOrder(200, 409);
        assertThat(count("select count(*) from membership where club_id = ? and account_id = ?", stage.drive().club().uuid(), accountId(stage.tu()))).isEqualTo(1);
        assertThat(statusAudits(stage.tu())).isEqualTo(1);
        assertThat(inbox(stage.president(), "Phan Thanh Tú đã nhận kết quả%")).isEqualTo(1);
    }

    @Test
    void pendingJoinRequestIsApprovedAndClubsWithoutProbationAdmitOfficially() throws Exception {
        var stage = stage();
        var club = stage.drive().club();
        jdbc.update("update club_settings set probation_step = false where club_id = ?", club.uuid());
        finalizeAsProposed(stage.drive(), 7);
        enroll(club, stage.tu(), null, MemberStatus.PENDING);
        jdbc.update("update membership set joined_on = null where club_id = ? and account_id = ?", club.uuid(), accountId(stage.tu()));
        long audits = statusAudits(stage.tu());
        var mine = expect(200, stage.tu().get("/me/applications")).path(0);
        expect(200, respond(stage.tu(), mine, "ACCEPT"));
        assertThat(count("select count(*) from membership where club_id = ? and account_id = ?", club.uuid(), accountId(stage.tu()))).isEqualTo(1);
        assertThat(memberOf(club, stage.tu())).isEqualTo("ACTIVE " + stage.music().id());
        assertThat(statusAudits(stage.tu())).isEqualTo(audits + 1);
        assertThat(jdbc.queryForList("select before_data::text from audit_log where action = 'CHANGE_MEMBER_STATUS' and actor_id = ? order by seq desc limit 1",
            String.class, accountId(stage.tu())).getFirst()).contains("PENDING");

        enrollFormer(club, stage.dat(), stage.music(), MembershipExit.RESIGNED, "Bận học kỳ quân sự");
        expect(200, respond(stage.dat(), expect(200, stage.dat().get("/me/applications")).path(0), "ACCEPT"));
        assertThat(jdbc.queryForList("select status from membership where club_id = ? and account_id = ? order by status", String.class, club.uuid(), accountId(stage.dat())))
            .containsExactly("ACTIVE", "LEFT");
    }

    @Test
    void answersAreRefusedForOthersStaleClosedDepartmentsMembersAndLateReplies() throws Exception {
        var stage = stage();
        var club = stage.drive().club();
        finalizeAsProposed(stage.drive(), 7);
        var tam = expect(200, stage.tam().get("/me/applications")).path(0);
        assertThat(tam.path("allowedActions")).isEmpty();
        assertThat(code(422, respond(stage.tam(), tam, "ACCEPT"))).isEqualTo("APPLICATION_NOT_ADMITTED");
        var tu = expect(200, stage.tu().get("/me/applications")).path(0);
        assertThat(code(404, respond(stage.tam(), tu, "ACCEPT"))).isEqualTo("APPLICATION_NOT_FOUND");
        assertThat(code(409, stage.tu().send("POST", responsePath(tu), "{\"decision\": \"ACCEPT\", \"version\": 99}"))).isEqualTo("VERSION_CONFLICT");
        assertThat(texts(expect(400, respond(stage.tu(), tu, "MAYBE")).path("errors"), "field")).containsExactly("decision");
        jdbc.update("update org_department set status = 'CLOSED', closed_on = current_date, close_reason = 'Gộp ban' where id = ?", UUID.fromString(stage.music().id()));
        assertThat(code(422, respond(stage.tu(), tu, "ACCEPT"))).isEqualTo("DEPARTMENT_CLOSED");

        var dat = expect(200, stage.dat().get("/me/applications")).path(0);
        enroll(club, stage.dat(), null, MemberStatus.ACTIVE);
        assertThat(code(422, respond(stage.dat(), dat, "ACCEPT"))).isEqualTo("ALREADY_MEMBER");
        jdbc.update("update recruitment_application set respond_by = now() - interval '1 second' where id = ?", UUID.fromString(dat.path("id").asString()));
        assertThat(code(422, respond(stage.dat(), dat, "DECLINE"))).isEqualTo("RESPONSE_EXPIRED");
        assertThat(expect(200, stage.dat().get("/me/applications")).path(0).path("allowedActions")).isEmpty();
        assertThat(statusAudits(stage.tu())).isZero();
        dissolve(club);
        assertThat(code(422, respond(stage.tu(), tu, "ACCEPT"))).isEqualTo("CLUB_DISSOLVED");
        assertThat(expect(200, respond(stage.tu(), tu, "DECLINE")).path("status").asString()).isEqualTo("DECLINED");
        assertThat(count("select count(*) from membership where club_id = ? and account_id = ?", club.uuid(), accountId(stage.tu()))).isZero();
    }

    @Test
    void lateAdmissionsExpireOnceAndOnTimeOnesStay() throws Exception {
        var stage = stage();
        finalizeAsProposed(stage.drive(), 7);
        jdbc.update("update recruitment_application set respond_by = now() - interval '1 second' where recruitment_id = ? and account_id = ?", stage.drive().uuid(),
            accountId(stage.dat()));
        scheduler.expireAdmissions();
        scheduler.expireAdmissions();
        assertThat(expect(200, stage.dat().get("/me/applications")).path(0).path("status").asString()).isEqualTo("DECLINED");
        assertThat(expect(200, stage.tu().get("/me/applications")).path(0).path("status").asString()).isEqualTo("ADMITTED");
        assertThat(inbox(stage.dat(), "Đã quá hạn nhận kết quả%")).isEqualTo(1);
        assertThat(inbox(stage.president(), "Lý Quốc Đạt quá hạn nhận kết quả%")).isEqualTo(1);
    }

    @Test
    void reservesAreCalledInOrderAndTheRecruitmentClosesWhenNobodyWaits() throws Exception {
        var stage = stage();
        var drive = stage.drive();
        var saved = finalizeAsProposed(drive, 7);
        assertThat(texts(saved.path("departmentResults"), "freeSlots")).containsExactly("0", "0");
        assertThat(code(403, callReserve(drive, stage.member(), stage.music().id(), saved))).isEqualTo("FORBIDDEN");
        assertThat(code(403, stage.member().send("POST", drive.path("/closure"), version(saved)))).isEqualTo("FORBIDDEN");
        assertThat(code(422, callReserve(drive, stage.president(), stage.music().id(), saved))).isEqualTo("NO_FREE_SLOT");
        assertThat(texts(expect(400, callReserve(drive, stage.president(), UUID.randomUUID().toString(), saved)).path("errors"), "field")).containsExactly("departmentId");
        var pending = expect(422, stage.president().send("POST", drive.path("/closure"), version(saved)));
        assertThat(pending.path("detail").asString()).isEqualTo("Còn 2 người trúng tuyển chưa trả lời.");

        for (var person : List.of(stage.tu(), stage.dat())) expect(200, respond(person, expect(200, person.get("/me/applications")).path(0), "DECLINE"));
        assertThat(inbox(stage.president(), "%từ chối nhận kết quả%")).isEqualTo(2);
        var free = recruitment(drive);
        assertThat(texts(free.path("departmentResults"), "freeSlots")).containsExactly("1", "1");
        var noReserve = expect(422, callReserve(drive, stage.president(), stage.logistics().id(), free));
        assertThat(noReserve.path("detail").asString()).isEqualTo("Ban Hậu cần không còn người dự bị.");
        assertThat(together(() -> callReserve(drive, stage.president(), stage.music().id(), free), () -> callReserve(drive, stage.president(), stage.music().id(), free)))
            .containsExactlyInAnyOrder(200, 409);
        var tam = expect(200, stage.tam().get("/me/applications")).path(0);
        assertThat(tam.path("status").asString()).isEqualTo("ADMITTED");
        assertThat(tam.path("outcome").path("reserveOrder").isNull()).isTrue();
        assertThat(Instant.parse(tam.path("outcome").path("respondBy").asString())).isAfter(Instant.now().plusSeconds(6 * 86400)).isBefore(Instant.now().plusSeconds(7 * 86400 + 60));
        assertThat(inbox(stage.tam(), "%Trúng tuyển từ danh sách dự bị")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select after_data::text from audit_log where object_id = ? and action = 'CALL_RESERVE'", String.class, drive.id()))
            .contains("Chuyên môn").doesNotContain("Vũ Minh Tâm");
        expect(200, respond(stage.tam(), tam, "ACCEPT"));
        var ready = recruitment(drive);
        assertThat(code(409, stage.president().send("POST", drive.path("/closure"), "{\"version\": 99}"))).isEqualTo("VERSION_CONFLICT");
        var closed = expect(200, stage.president().send("POST", drive.path("/closure"), version(ready)));
        assertThat(code(422, callReserve(drive, stage.president(), stage.music().id(), closed))).isEqualTo("RECRUITMENT_NOT_FINALIZED");
        assertThat(code(422, stage.president().send("POST", drive.path("/closure"), version(closed)))).isEqualTo("RECRUITMENT_NOT_FINALIZED");
    }

    @Test
    void dissolvedClubsAcceptNoResultChanges() throws Exception {
        var stage = stage();
        dissolve(stage.drive().club());
        for (var path : List.of("/finalization", "/reserve-calls", "/closure")) {
            assertThat(code(422, stage.president().send("POST", stage.drive().path(path), "{}"))).isEqualTo("CLUB_DISSOLVED");
        }
    }

    @Test
    void recruitmentWhereEveryoneWithdrewCanStillBeFinalizedAndClosed() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 1));
        var person = person(club, "tu", "Phan Thanh Tú");
        var id = apply(drive, person, music);
        expect(200, person.send("POST", "/me/applications/" + id + "/withdrawal", "{\"version\": 0}"));
        deadlinePassed(drive);
        assertThat(proposal(drive).path("rows")).isEmpty();
        var saved = finalizeAsProposed(drive, 7);
        assertThat(expect(200, person.get("/me/applications")).path(0).path("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(expect(200, club.president().send("POST", drive.path("/closure"), version(saved))).path("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void databaseKeepsReserveOrdersUniqueAndOutcomesComplete() throws Exception {
        var stage = stage();
        finalizeAsProposed(stage.drive(), 7);
        var drive = stage.drive().uuid();
        assertThatThrownBy(() -> jdbc.update("""
            update recruitment_application set status = 'RESERVE', reserve_order = 1, respond_by = null, outcome_department_id = ?, outcome_department_name = 'Chuyên môn'
            where recruitment_id = ? and status = 'NOT_ADMITTED'
            """, UUID.fromString(stage.music().id()), drive)).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("recruitment_application_reserve_uq");
        assertThatThrownBy(() -> jdbc.update("update recruitment_application set respond_by = null where recruitment_id = ? and status = 'ADMITTED'", drive))
            .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("recruitment_application_deadline_ck");
    }

    private Stage stage() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var logistics = department(club, "Hậu cần");
        var member = member(club, "member", "Trần Thành Viên", music, MemberStatus.ACTIVE);
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 1), new Quota(logistics, 1));
        var tu = person(club, "tu", "Phan Thanh Tú");
        var tam = person(club, "tam", "Vũ Minh Tâm");
        var dat = person(club, "dat", "Lý Quốc Đạt");
        var yen = person(club, "yen", "Đỗ Hải Yến");
        var ids = List.of(apply(drive, tu, music), apply(drive, tam, music), apply(drive, dat, music, logistics), apply(drive, yen, logistics));
        var scores = List.of(90, 85, 70);
        for (int index = 0; index < scores.size(); index++) for (int round = 0; round < 2; round++) pass(drive, ids.get(index), round, scores.get(index));
        expect(200, club.president().send("PUT", drive.path("/applications/" + ids.get(3) + "/rounds/" + drive.roundIds().getFirst()),
            "{\"result\": \"FAIL\", \"score\": null, \"note\": \"Chưa phù hợp.\", \"version\": 0}"));
        deadlinePassed(drive);
        return new Stage(drive, music, logistics, member, tu, tam, dat, yen);
    }

    private void pass(Drive drive, String application, int round, int score) throws Exception {
        long version = count("select version from recruitment_application where id = ?", UUID.fromString(application));
        expect(200, drive.club().president().send("PUT", drive.path("/applications/" + application + "/rounds/" + drive.roundIds().get(round)),
            "{\"result\": \"PASS\", \"score\": " + score + ", \"note\": \"\", \"version\": " + version + "}"));
    }

    private JsonNode proposal(Drive drive) throws Exception {
        return expect(200, drive.club().president().get(drive.path("/result-proposal")));
    }

    private JsonNode finalizeAsProposed(Drive drive, int days) throws Exception {
        var proposal = proposal(drive);
        return expect(200, drive.club().president().send("POST", drive.path("/finalization"), finalizeBody(decisions(proposal), days, proposal.path("version").asLong())));
    }

    private static HttpResponse<String> finalizeWith(Stage stage, Session actor, String decisions, int days, long version) throws Exception {
        return actor.send("POST", stage.drive().path("/finalization"), finalizeBody(decisions, days, version));
    }

    private static String finalizeBody(String decisions, int days, long version) {
        return "{\"decisions\": [" + decisions + "], \"responseDays\": " + days + ", \"version\": " + version + "}";
    }

    private static String decisions(JsonNode proposal) {
        var rows = new java.util.ArrayList<String>();
        proposal.path("rows").forEach(row -> rows.add("{\"applicationId\": \"" + row.path("application").path("id").asString() + "\", \"decision\": "
            + row.path("decision") + ", \"departmentId\": " + row.path("departmentId") + ", \"reserveOrder\": " + row.path("reserveOrder") + "}"));
        return String.join(", ", rows);
    }

    private static HttpResponse<String> callReserve(Drive drive, Session actor, String department, JsonNode recruitment) throws Exception {
        return actor.send("POST", drive.path("/reserve-calls"), "{\"departmentId\": \"" + department + "\", \"version\": " + recruitment.path("version").asLong() + "}");
    }

    private static HttpResponse<String> respond(Session applicant, JsonNode application, String decision) throws Exception {
        return applicant.send("POST", responsePath(application), "{\"decision\": \"" + decision + "\", \"version\": " + application.path("version").asLong() + "}");
    }

    private static String responsePath(JsonNode application) {
        return "/me/applications/" + application.path("id").asString() + "/response";
    }

    private static String version(JsonNode recruitment) {
        return "{\"version\": " + recruitment.path("version").asLong() + "}";
    }

    private List<String> outcomeNames(Drive drive, String outcome) throws Exception {
        return texts(expect(200, drive.club().president().get(drive.path("/applications?outcome=" + outcome))).path("content"), "applicant", "fullName");
    }

    private String memberOf(Club club, Session person) {
        return jdbc.queryForObject("select status || ' ' || main_department_id from membership where club_id = ? and account_id = ?", String.class, club.uuid(), accountId(person));
    }

    private long statusAudits(Session person) {
        return count("select count(*) from audit_log where action = 'CHANGE_MEMBER_STATUS' and actor_id = ?", accountId(person));
    }

    private long inbox(Session person, String title) {
        return count("""
            select count(*) from notification_recipient r join notification n on n.id = r.notification_id where r.account_id = ? and n.title like ?
            """, accountId(person), title);
    }

    private String noticeTo(Session person, String title) {
        return jdbc.queryForObject("""
            select n.body from notification_recipient r join notification n on n.id = r.notification_id where r.account_id = ? and n.title like ?
            """, String.class, accountId(person), title);
    }

    private record Stage(Drive drive, Department music, Department logistics, Session member, Session tu, Session tam, Session dat, Session yen) {
        Session president() {
            return drive.club().president();
        }
    }
}
