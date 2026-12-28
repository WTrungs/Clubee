package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class RoundReviewFlowIT extends RecruitmentFlow {
    private static final List<String> ROUNDS = List.of("Lọc đơn", "Phỏng vấn");

    @Test
    void passMovesOnFailEliminatesAndLaterRoundsLockEarlierOnes() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var dat = apply(drive, person(club, "dat", "Lý Quốc Đạt"), music);
        var tu = apply(drive, person(club, "tu", "Phan Thanh Tú"), music);

        var screened = expect(200, review(drive, club.president(), dat, 0, pass(70)));
        assertThat(screened.path("currentRoundId").asString()).isEqualTo(drive.roundIds().get(1));
        assertThat(screened.path("totalScore").asInt()).isEqualTo(70);
        assertThat(screened.path("roundResults").path(0).path("by").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
        assertThat(code(422, review(drive, club.president(), tu, 1, pass(90)))).isEqualTo("ROUND_NOT_REACHED");

        var eliminated = expect(200, review(drive, club.president(), dat, 0, fail("Chưa phù hợp lịch sinh hoạt.")));
        assertThat(eliminated.path("status").asString()).isEqualTo("ELIMINATED");
        assertThat(eliminated.path("actionRequired").asBoolean()).isFalse();
        assertThat(code(422, review(drive, club.president(), dat, 1, pass(90)))).isEqualTo("ROUND_NOT_REACHED");
        expect(200, review(drive, club.president(), dat, 0, pass(60)));
        var done = expect(200, review(drive, club.president(), dat, 1, pass(75)));
        assertThat(done.path("totalScore").asInt()).isEqualTo(135);
        assertThat(texts(done.path("roundResults"), "editable")).containsExactly("false", "true");
        assertThat(code(422, review(drive, club.president(), dat, 0, pass(65)))).isEqualTo("ROUND_LOCKED");
        assertThat(count("select count(*) from recruitment_round_result where application_id = ?", UUID.fromString(dat))).isEqualTo(2);

        var detail = recruitment(drive);
        assertThat(texts(detail.path("roundStats"), "pending")).containsExactly("1", "0");
        assertThat(texts(detail.path("roundStats"), "passed")).containsExactly("1", "1");
        assertThat(detail.path("actionCount").asLong()).isEqualTo(2);
        assertThat(texts(detail.path("allowedActions"))).contains("REVIEW_ROUNDS");
        assertThat(idsIn(drive, "roundId=" + drive.roundIds().getFirst() + "&roundState=PENDING")).containsExactly(tu);
        assertThat(idsIn(drive, "roundId=" + drive.roundIds().get(1) + "&roundState=PASSED")).containsExactly(dat);
        assertThat(idsIn(drive, "roundId=" + drive.roundIds().getFirst())).containsExactly(dat, tu);
        assertThat(code(400, club.president().get(drive.path("/applications?roundState=PENDING")))).isEqualTo("VALIDATION");
        assertThat(code(400, club.president().get(drive.path("/applications?roundId=" + UUID.randomUUID())))).isEqualTo("VALIDATION");
        assertThat(code(400, club.president().get(drive.path("/applications?roundState=SOON&roundId=" + drive.roundIds().getFirst())))).isEqualTo("VALIDATION");
    }

    @Test
    void checksRightsClubVersionStateThenFieldsAndKeepsData() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var judge = member(club, "judge", "Phạm Giám Khảo", music, MemberStatus.ACTIVE);
        var drive = openDrive(club, ROUNDS, List.of(judge), new Quota(music, 2));
        var applicant = person(club, "dat", "Lý Quốc Đạt");
        var application = apply(drive, applicant, music);
        var invalid = pass(500);

        assertThat(code(403, review(drive, judge, application, 0, invalid))).isEqualTo("FORBIDDEN");
        assertThat(code(403, review(drive, applicant, application, 0, invalid))).isEqualTo("NOT_A_MEMBER");
        var other = newClub();
        assertThat(code(404, other.president().send("PUT", roundPath(drive, application, 0).replace(club.id(), other.id()), body(pass(70), 0))))
            .isEqualTo("APPLICATION_NOT_FOUND");
        assertThat(code(409, club.president().send("PUT", roundPath(drive, application, 0), body(invalid, 99)))).isEqualTo("VERSION_CONFLICT");
        var fields = expect(400, review(drive, club.president(), application, 0, invalid));
        assertThat(fields.path("detail").asString()).isEqualTo("Kết quả vòng chưa hợp lệ.");
        assertThat(texts(fields.path("errors"), "field")).containsExactly("score");
        assertThat(texts(expect(400, review(drive, club.president(), application, 0, "\"result\": \"PASS\", \"score\": 7.5, \"note\": \"\"")).path("errors"), "field"))
            .containsExactly("score");
        assertThat(texts(expect(400, review(drive, club.president(), application, 0, fail("ngắn"))).path("errors"), "field")).containsExactly("note");
        assertThat(count("select count(*) from recruitment_round_result where recruitment_id = ?", drive.uuid())).isZero();
        assertThat(versionOf(application)).isZero();

        assertThat(together(() -> club.president().send("PUT", roundPath(drive, application, 0), body(pass(70), 0)),
            () -> club.president().send("PUT", roundPath(drive, application, 0), body(pass(80), 0)))).containsExactlyInAnyOrder(200, 409);
        expect(200, review(drive, club.president(), application, 0, pass(90)));
        assertThat(versionOf(application)).isEqualTo(2);

        deadlinePassed(drive);
        expect(200, review(drive, club.president(), application, 0, fail("Tệ quá 👎")));
        jdbc.update("update recruitment set closed_at = now(), close_reason = 'Đóng để thử' where id = ?", drive.uuid());
        var finalized = expect(422, review(drive, club.president(), application, 0, pass(80)));
        assertThat(finalized.path("code").asString()).isEqualTo("RECRUITMENT_FINALIZED");
        assertThat(finalized.path("detail").asString()).isEqualTo("Đợt tuyển đã chốt kết quả nên không sửa kết quả vòng được.");
        jdbc.update("update recruitment set closed_at = null, close_reason = null where id = ?", drive.uuid());
        opened(drive);
        expect(200, review(drive, club.president(), application, 0, pass(80)));

        expect(200, applicant.send("POST", "/me/applications/" + application + "/withdrawal", "{\"version\": 4}"));
        assertThat(code(422, review(drive, club.president(), application, 0, pass(80)))).isEqualTo("APPLICATION_WITHDRAWN");
        dissolve(club);
        assertThat(code(422, review(drive, club.president(), application, 0, pass(80)))).isEqualTo("CLUB_DISSOLVED");
        assertThat(texts(recruitment(drive).path("allowedActions"))).containsExactly("VIEW_APPLICATIONS");
    }

    @Test
    void warnsAboutPreviousApplicationsAndMemberships() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var past = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var dat = person(club, "dat", "Lý Quốc Đạt");
        enrollFormer(club, dat, music, MembershipExit.REMOVED, "Vắng nhiều buổi không báo.");
        var old = apply(past, dat, music);
        expect(200, review(past, club.president(), old, 0, pass(70)));
        expect(200, review(past, club.president(), old, 1, fail("Chưa sắp xếp được lịch.")));
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var again = apply(drive, dat, music);
        var fresh = apply(drive, person(club, "tu", "Phan Thanh Tú"), music);
        var rejected = person(club, "rejected", "Người Bị Từ Chối");
        enrollFormer(club, rejected, null, MembershipExit.REJECTED, "Chưa đủ buổi thử.");
        jdbc.update("update membership set joined_on = null where account_id = ? and club_id = ?", accountId(rejected), club.uuid());
        var refused = apply(drive, rejected, music);

        var rows = expect(200, club.president().get(drive.path("/applications"))).path("content");
        assertThat(texts(rows, "id")).containsExactly(again, fresh, refused);
        assertThat(rows.path(0).path("priorHistory").toString()).isEqualTo("{\"applications\":1,\"eliminated\":true,\"formerMember\":true}");
        assertThat(rows.path(1).path("priorHistory").isNull()).isTrue();
        assertThat(rows.path(2).path("priorHistory").toString()).isEqualTo("{\"applications\":0,\"eliminated\":true,\"formerMember\":false}");

        var history = expect(200, club.president().get(drive.path("/applications/" + again))).path("history");
        var prior = history.path("applications").path(0);
        assertThat(prior.path("id").asString()).isEqualTo(old);
        assertThat(prior.path("totalScore").asInt()).isEqualTo(70);
        assertThat(prior.path("eliminationNote").asString()).isEqualTo("Chưa sắp xếp được lịch.");
        assertThat(texts(prior.path("roundResults"), "roundName")).containsExactlyElementsOf(ROUNDS);
        assertThat(texts(history.path("memberships"), "reason")).containsExactly("Vắng nhiều buổi không báo.");
        var elsewhere = newClub();
        var elsewhereMusic = department(elsewhere, "Chuyên môn");
        var elsewhereDrive = openDrive(elsewhere, ROUNDS, List.of(), new Quota(elsewhereMusic, 1));
        apply(elsewhereDrive, dat, elsewhereMusic);
        assertThat(expect(200, elsewhere.president().get(elsewhereDrive.path("/applications"))).path("content").path(0).path("priorHistory").isNull()).isTrue();
    }

    @Test
    void databaseRefusesInconsistentResults() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var drive = openDrive(club, ROUNDS, List.of(), new Quota(music, 2));
        var application = UUID.fromString(apply(drive, person(club, "tu", "Phan Thanh Tú"), music));
        assertThatThrownBy(() -> insertResult(drive, application, "PASS", null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertResult(drive, application, "PASS", 101)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertResult(drive, application, "FAIL", 10)).isInstanceOf(DataIntegrityViolationException.class);
        insertResult(drive, application, "PASS", 80);
        assertThatThrownBy(() -> insertResult(drive, application, "PASS", 90)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertResult(Drive drive, UUID application, String outcome, Integer score) {
        jdbc.update("""
            insert into recruitment_round_result (id, recruitment_id, application_id, round_id, round_name, outcome, score, note, reviewed_by,
                reviewer_name, reviewed_at, created_at, updated_at, version)
            values (?, ?, ?, ?, 'Lọc đơn', ?, ?, 'Nhận xét mẫu', ?, 'Người xét', now(), now(), now(), 0)
            """, UUID.randomUUID(), drive.uuid(), application, UUID.fromString(drive.roundIds().getFirst()), outcome, score, UUID.randomUUID());
    }

    private List<String> idsIn(Drive drive, String query) throws Exception {
        return texts(expect(200, drive.club().president().get(drive.path("/applications?" + query))).path("content"), "id");
    }

    private HttpResponse<String> review(Drive drive, Session actor, String application, int round, String fields) throws Exception {
        return actor.send("PUT", roundPath(drive, application, round), body(fields, versionOf(application)));
    }

    private static String roundPath(Drive drive, String application, int round) {
        return drive.path("/applications/" + application + "/rounds/" + drive.roundIds().get(round));
    }

    private static String body(String fields, long version) {
        return "{" + fields + ", \"version\": " + version + "}";
    }

    private static String pass(int score) {
        return "\"result\": \"PASS\", \"score\": " + score + ", \"note\": \"\"";
    }

    private static String fail(String note) {
        return "\"result\": \"FAIL\", \"score\": null, \"note\": \"" + note + "\"";
    }

    private long versionOf(String application) {
        return jdbc.queryForObject("select version from recruitment_application where id = ?", Long.class, UUID.fromString(application));
    }
}
