package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.StudentFixtures;
import com.clubee.server.modules.member.api.MemberStatus;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;

class JudgingFlowIT extends RecruitmentFlow {
    private static final List<String> ROUNDS = List.of("Lọc đơn", "Phỏng vấn");

    @Test
    void judgesDeclareThenScoreUntilTheBoardDecidesTheRound() throws Exception {
        var stage = stage();
        var linh = stage.linh();
        assertThat(texts(expect(200, linh.get(stage.drive().club().path(""))).path("allowedActions"))).contains("VIEW_JUDGING");
        assertThat(texts(expect(200, linh.get(stage.drive().path(""))).path("allowedActions"))).containsExactly("JUDGE");
        assertThat(code(422, linh.send("PUT", cardPath(stage, 0), card(stage, 30, 20, 20, null)))).isEqualTo("DECLARATION_REQUIRED");
        assertThat(texts(expect(400, declare(stage, linh, true, "")).path("errors"), "field")).containsExactly("note");
        var declared = expect(200, declare(stage, linh, false, ""));
        assertThat(declared.path("percent").isNull()).isTrue();
        assertThat(declared.path("submittedAt").isNull()).isTrue();
        assertThat(expect(422, declare(stage, linh, true, "Anh em họ.")).path("detail").asString()).isEqualTo("Bạn đã khai cho đơn này ở vòng này.");
        assertThat(recruitment(stage.drive()).path("criteriaLocked").asBoolean()).isFalse();

        var invalid = expect(400, linh.send("PUT", cardPath(stage, 0), card(stage, 41, 20, 20, null)));
        assertThat(texts(invalid.path("errors"), "message")).containsExactly("Điểm Âm nhạc là số nguyên từ 0 đến 40.");
        var saved = expect(200, linh.send("PUT", cardPath(stage, 0), card(stage, 36, 27, 27, null)));
        assertThat(saved.path("percent").asInt()).isEqualTo(90);
        assertThat(texts(saved.path("scores"), "criterionName")).containsExactly("Âm nhạc", "Thái độ", "Đồng đội");
        assertThat(code(409, linh.send("PUT", cardPath(stage, 0), card(stage, 30, 27, 27, null)))).isEqualTo("VERSION_CONFLICT");
        var version = saved.path("version").asLong();
        assertThat(together(() -> linh.send("PUT", cardPath(stage, 0), card(stage, 30, 27, 27, version)),
            () -> linh.send("PUT", cardPath(stage, 0), card(stage, 31, 27, 27, version)))).containsExactlyInAnyOrder(200, 409);
        expect(200, linh.send("PUT", cardPath(stage, 0), card(stage, 36, 27, 27, version + 1)));

        expect(200, declare(stage, stage.ha(), true, "Anh em họ."));
        assertThat(code(422, stage.ha().send("PUT", cardPath(stage, 0), card(stage, 30, 20, 20, null)))).isEqualTo("JUDGE_CONFLICT");
        assertThat(expect(422, declare(stage, stage.ha(), false, "")).path("detail").asString()).contains("không đổi lại được");

        var detail = recruitment(stage.drive());
        assertThat(detail.path("criteriaLocked").asBoolean()).isTrue();
        assertThat(code(422, stage.president().send("PATCH", stage.drive().path(""), "{\"criteria\": [], \"version\": " + detail.path("version").asLong() + "}")))
            .isEqualTo("CRITERIA_IN_USE");
        var unchanged = expect(200, stage.president().send("PATCH", stage.drive().path(""),
            "{\"criteria\": " + detail.path("criteria") + ", \"version\": " + detail.path("version").asLong() + "}"));
        assertThat(unchanged.path("version").asLong()).isEqualTo(detail.path("version").asLong());

        var cards = expect(200, stage.president().get(stage.drive().path("/applications/" + stage.applicationId() + "/scorecards"))).path("rounds").path(0);
        assertThat(cards.path("average").asInt()).isEqualTo(90);
        assertThat(texts(cards.path("cards"), "judge", "fullName")).containsExactly("Nguyễn Hà", "Phạm Linh");
        assertThat(texts(cards.path("cards"), "related")).containsExactly("true", "false");
        var own = expect(200, stage.ha().get(stage.drive().path("/applications/" + stage.applicationId() + "/scorecards"))).path("rounds").path(0);
        assertThat(texts(own.path("cards"), "judge", "fullName")).containsExactly("Nguyễn Hà");
        assertThat(own.path("average").isNull()).isTrue();

        expect(200, stage.president().send("PUT", stage.drive().path("/applications/" + stage.applicationId() + "/rounds/" + stage.drive().roundIds().getFirst()),
            "{\"result\": \"PASS\", \"score\": 90, \"note\": \"\", \"version\": 0}"));
        assertThat(code(422, linh.send("PUT", cardPath(stage, 0), card(stage, 30, 27, 27, version + 2)))).isEqualTo("ROUND_DECIDED");
        assertThat(count("select count(*) from recruitment_scorecard where application_id = ?", UUID.fromString(stage.applicationId()))).isEqualTo(2);
    }

    @Test
    void boardForJudgesHidesContactsAndPutsLaterRoundsFirst() throws Exception {
        var stage = stage();
        collectStudentIds(stage.drive().club(), true);
        var music = new Department(jdbc.queryForObject("select id from org_department where club_id = ? and name = 'Chuyên môn'", UUID.class,
            stage.drive().club().uuid()).toString(), "Chuyên môn");
        var early = person(stage.drive().club(), "an", "An Đến Sau");
        apply(stage.drive(), early, music);
        expect(200, stage.president().send("PUT", stage.drive().path("/applications/" + stage.applicationId() + "/rounds/" + stage.drive().roundIds().getFirst()),
            "{\"result\": \"PASS\", \"score\": 80, \"note\": \"\", \"version\": 0}"));
        expect(200, stage.linh().send("PUT", stage.drive().path("/applications/" + stage.applicationId() + "/rounds/" + stage.drive().roundIds().get(1)
            + "/conflict-declaration"), "{\"related\": false, \"note\": \"\"}"));

        var board = expect(200, stage.linh().get(stage.drive().path("/judging")));
        assertThat(texts(board.path("criteria"), "maxScore")).containsExactly("40", "30", "30");
        assertThat(texts(board.path("rows"), "roundName")).containsExactly("Phỏng vấn", "Lọc đơn");
        assertThat(texts(board.path("rows").path(0).path("allowedActions"))).containsExactly("SCORE");
        assertThat(texts(board.path("rows").path(1).path("allowedActions"))).containsExactly("DECLARE");
        assertThat(board.path("rows").path(1).path("related").isNull()).isTrue();
        assertThat(board.path("rows").path(0).path("application").path("answers").path(0).path("text").asString()).isEqualTo("Muốn học cùng mọi người.");
        assertThat(board.toString()).doesNotContain("@example.com", "studentId", StudentFixtures.studentIdOf(early.email), "phone");
    }

    @Test
    void onlyJudgesOfTheRecruitmentWriteCards() throws Exception {
        var stage = stage();
        var plain = member(stage.drive().club(), "plain", "Trần Thành Viên", null, MemberStatus.ACTIVE);
        var other = newClub();
        for (var path : List.of(cardPath(stage, 0), stage.drive().path(round(stage, 0) + "/conflict-declaration"))) {
            for (var outsider : List.of(plain, stage.president())) {
                assertThat(code(403, outsider.send("PUT", path, card(stage, 1, 1, 1, null)))).isEqualTo("NOT_A_JUDGE");
            }
            assertThat(code(403, stage.applicant().send("PUT", path, card(stage, 1, 1, 1, null)))).isEqualTo("NOT_A_MEMBER");
            assertThat(code(404, other.president().send("PUT", path.replace(stage.drive().club().id(), other.id()), card(stage, 1, 1, 1, null))))
                .isEqualTo("APPLICATION_NOT_FOUND");
            assertThat(code(422, stage.linh().send("PUT", path.replace(stage.drive().roundIds().getFirst(), stage.drive().roundIds().get(1)),
                card(stage, 1, 1, 1, null)))).isEqualTo("NOT_IN_ROUND");
        }
        for (var path : List.of("/judging", "/applications/" + stage.applicationId() + "/scorecards")) {
            assertThat(code(403, plain.get(stage.drive().path(path)))).isEqualTo(path.equals("/judging") ? "NOT_A_JUDGE" : "FORBIDDEN");
            assertThat(code(403, stage.applicant().get(stage.drive().path(path)))).isEqualTo("NOT_A_MEMBER");
        }
        assertThat(count("select count(*) from recruitment_scorecard where recruitment_id = ?", stage.drive().uuid())).isZero();

        assertThat(together(() -> declare(stage, stage.linh(), false, ""), () -> declare(stage, stage.linh(), false, ""))).containsExactlyInAnyOrder(200, 422);
        dissolve(stage.drive().club());
        assertThat(code(422, stage.linh().send("PUT", cardPath(stage, 0), card(stage, 1, 1, 1, null)))).isEqualTo("CLUB_DISSOLVED");
        assertThat(texts(expect(200, stage.linh().get(stage.drive().path("/judging"))).path("rows").path(0).path("allowedActions"))).isEmpty();
        assertThat(texts(expect(200, stage.linh().get(stage.drive().path(""))).path("allowedActions"))).isEmpty();
        jdbc.update("update club set status = 'ACTIVE' where id = ?", stage.drive().club().uuid());
        jdbc.update("update recruitment set closed_at = now(), close_reason = 'Đóng để thử' where id = ?", stage.drive().uuid());
        assertThat(code(403, stage.linh().get(stage.drive().path("/judging")))).isEqualTo("NOT_A_JUDGE");
    }

    @Test
    void recruitmentWithoutCriteriaUsesOneGeneralScore() throws Exception {
        var stage = stage();
        var version = recruitment(stage.drive()).path("version").asLong();
        expect(200, stage.president().send("PATCH", stage.drive().path(""), "{\"criteria\": [], \"version\": " + version + "}"));
        expect(200, declare(stage, stage.linh(), false, ""));
        var criterion = expect(200, stage.linh().get(stage.drive().path("/judging"))).path("criteria").path(0);
        assertThat(criterion.path("id").asString()).isEqualTo("general");
        assertThat(criterion.path("maxScore").asInt()).isEqualTo(100);
        var saved = expect(200, stage.linh().send("PUT", cardPath(stage, 0), """
            {"scores": [{"criterionId": "general", "score": 68}], "comment": "", "conclusion": "CONSIDER", "version": null}
            """));
        assertThat(saved.path("percent").asInt()).isEqualTo(68);
    }

    @Test
    void removedJudgesAndOtherClubsLoseAccess() throws Exception {
        var stage = stage();
        var other = newClub();
        for (var path : List.of("/judging", "/applications/" + stage.applicationId() + "/scorecards")) {
            assertThat(code(404, other.president().get(stage.drive().pathIn(other, path)))).isEqualTo(path.equals("/judging") ? "RECRUITMENT_NOT_FOUND" : "APPLICATION_NOT_FOUND");
        }
        expect(200, declare(stage, stage.linh(), false, ""));
        var version = recruitment(stage.drive()).path("version").asLong();
        expect(200, stage.president().send("PATCH", stage.drive().path(""), "{\"judgeIds\": [\"" + accountId(stage.ha()) + "\"], \"version\": " + version + "}"));
        assertThat(code(403, stage.linh().get(stage.drive().path("/judging")))).isEqualTo("NOT_A_JUDGE");
        assertThat(code(403, stage.linh().send("PUT", cardPath(stage, 0), card(stage, 1, 1, 1, null)))).isEqualTo("NOT_A_JUDGE");
        expect(200, stage.ha().get(stage.drive().path("/judging")));
    }

    @Test
    void databaseRefusesScoresFromRelatedJudges() throws Exception {
        var stage = stage();
        expect(200, declare(stage, stage.ha(), true, "Anh em họ."));
        assertThatThrownBy(() -> jdbc.update("""
            update recruitment_scorecard set submitted_at = now(), conclusion = 'PASS', scores = '[{}]' where judge_id = ?
            """, accountId(stage.ha()))).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("recruitment_scorecard_conflict_ck");
    }

    private Stage stage() throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var linh = member(club, "linh", "Phạm Linh", music, MemberStatus.ACTIVE);
        var ha = member(club, "ha", "Nguyễn Hà", music, MemberStatus.ACTIVE);
        var drive = openDrive(club, ROUNDS, List.of(linh, ha), new Quota(music, 3));
        var detail = expect(200, club.president().send("PATCH", drive.path(""), """
            {"criteria": [{"id": null, "name": "Âm nhạc", "maxScore": 40}, {"id": null, "name": "Thái độ", "maxScore": 30},
            {"id": null, "name": "Đồng đội", "maxScore": 30}], "version": %d}
            """.formatted(recruitment(drive).path("version").asLong())));
        var criteria = new ArrayList<String>();
        detail.path("criteria").forEach((JsonNode criterion) -> criteria.add(criterion.path("id").asString()));
        var applicant = person(club, "tu", "Phan Thanh Tú");
        return new Stage(drive, criteria, linh, ha, applicant, apply(drive, applicant, music));
    }

    private static String round(Stage stage, int index) {
        return "/applications/" + stage.applicationId() + "/rounds/" + stage.drive().roundIds().get(index);
    }

    private static String cardPath(Stage stage, int index) {
        return stage.drive().path(round(stage, index) + "/my-scorecard");
    }

    private static HttpResponse<String> declare(Stage stage, Session judge, boolean related, String note) throws Exception {
        return judge.send("PUT", stage.drive().path(round(stage, 0) + "/conflict-declaration"), "{\"related\": " + related + ", \"note\": \"" + note + "\"}");
    }

    private static String card(Stage stage, int music, int attitude, int team, Long version) {
        return """
            {"scores": [{"criterionId": "%s", "score": %d}, {"criterionId": "%s", "score": %d}, {"criterionId": "%s", "score": %d}],
            "comment": "Rất chắc nhịp.", "conclusion": "PASS", "version": %s}
            """.formatted(stage.criteria().get(0), music, stage.criteria().get(1), attitude, stage.criteria().get(2), team, version);
    }

    private record Stage(Drive drive, List<String> criteria, Session linh, Session ha, Session applicant, String applicationId) {
        Session president() {
            return drive.club().president();
        }
    }
}
