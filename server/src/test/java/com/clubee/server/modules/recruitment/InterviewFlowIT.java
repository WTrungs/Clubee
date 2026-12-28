package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.modules.member.api.MemberStatus;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;

class InterviewFlowIT extends RecruitmentFlow {
    private static final List<String> ROUNDS = List.of("Lọc đơn", "Phỏng vấn");

    @Test
    void boardRunsSlotsAndApplicantsHearAboutThem() throws Exception {
        var stage = stage(1);
        var judge = stage.judge();
        var first = slot(stage, 1, 24, judge);
        assertThat(texts(first.path("judges"), "fullName")).containsExactly("Phạm Giám Khảo");
        assertThat(texts(first.path("allowedActions"))).containsExactly("EDIT", "CANCEL");
        assertThat(inbox(stage.first(), "%đã có ca phỏng vấn")).isEqualTo(1);
        assertThat(inbox(stage.waiting(), "%đã có ca phỏng vấn")).isZero();

        expect(200, book(stage.first(), stage.firstId(), first.path("id").asString()));
        slot(stage, 2, 30);
        assertThat(inbox(stage.first(), "%đã có ca phỏng vấn")).isEqualTo(1);
        var rows = expect(200, stage.president().get(stage.drive().path("/interview-slots?roundId=" + stage.drive().roundIds().get(1))));
        assertThat(texts(rows, "booked")).containsExactly("1", "0");
        assertThat(texts(rows.path(0).path("bookings"), "applicant", "fullName")).containsExactly("Phan Thanh Tú");
        assertThat(texts(expect(200, stage.president().get(stage.drive().path("/applications"))).path("content").path(0).path("interviews"), "roundName"))
            .containsExactly("Phỏng vấn");
        assertThat(texts(recruitment(stage.drive()).path("allowedActions"))).contains("MANAGE_INTERVIEWS");
        assertThat(code(400, stage.president().get(stage.drive().path("/interview-slots?roundId=" + UUID.randomUUID())))).isEqualTo("VALIDATION");

        var path = stage.drive().path("/interview-slots/" + first.path("id").asString());
        var below = expect(422, stage.president().send("PATCH", path, slotBody(null, 24, 0, first.path("version").asLong())));
        assertThat(below.path("code").asString()).isEqualTo("CAPACITY_BELOW_BOOKED");
        assertThat(below.path("detail").asString()).isEqualTo("Đã có 1 ứng viên chọn ca này nên sức chứa không nhỏ hơn 1.");
        assertThat(code(409, stage.president().send("PATCH", path, slotBody(null, 24, 2, 9)))).isEqualTo("VERSION_CONFLICT");
        var moved = expect(200, stage.president().send("PATCH", path, slotBody(null, 26, 2, first.path("version").asLong())));
        assertThat(moved.path("version").asLong()).isEqualTo(first.path("version").asLong() + 1);
        assertThat(inbox(stage.first(), "%đổi giờ hoặc nơi")).isEqualTo(1);

        assertThat(code(409, stage.president().send("POST", path + "/cancellation", "{\"version\": 9}"))).isEqualTo("VERSION_CONFLICT");
        var cancelled = expect(200, stage.president().send("POST", path + "/cancellation", "{\"version\": " + moved.path("version").asLong() + "}"));
        assertThat(cancelled.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("booked").asInt()).isZero();
        assertThat(cancelled.path("allowedActions")).isEmpty();
        assertThat(inbox(stage.first(), "%bị hủy")).isEqualTo(1);
        assertThat(code(422, stage.president().send("POST", path + "/cancellation", "{\"version\": " + cancelled.path("version").asLong() + "}")))
            .isEqualTo("SLOT_CANCELLED");
        assertThat(code(422, stage.president().send("PATCH", path, slotBody(null, 26, 2, cancelled.path("version").asLong())))).isEqualTo("SLOT_CANCELLED");
        assertThat(expect(422, book(stage.first(), stage.firstId(), first.path("id").asString())).path("detail").asString()).isEqualTo("Ca đã hủy. Chọn ca khác.");
        assertThat(expect(200, stage.first().get("/recruitments/" + stage.drive().id() + "/interview-slots")).path("booking").isNull()).isTrue();
        assertThat(texts(expect(200, stage.president().get(stage.drive().path("/interview-slots"))), "status")).containsExactly("ACTIVE", "CANCELLED");
        assertThat(count("select count(*) from recruitment_interview_booking where slot_id = ? and released_at is not null",
            UUID.fromString(first.path("id").asString()))).isEqualTo(1);
    }

    @Test
    void writingSlotsNeedsRightClubFieldsAndAnUndecidedRecruitment() throws Exception {
        var stage = stage(1);
        var round = stage.drive().roundIds().get(1);
        var slots = stage.drive().path("/interview-slots");
        var created = slot(stage, 1, 24);
        var one = slots + "/" + created.path("id").asString();
        var other = newClub();
        for (var request : List.of(new String[] {"POST", ""}, new String[] {"PATCH", "/" + created.path("id").asString()},
            new String[] {"POST", "/" + created.path("id").asString() + "/cancellation"})) {
            var body = slotBody(round, 24, 1, 0);
            assertThat(code(403, stage.judge().send(request[0], slots + request[1], body))).isEqualTo("FORBIDDEN");
            assertThat(code(403, stage.first().send(request[0], slots + request[1], body))).isEqualTo("NOT_A_MEMBER");
            assertThat(code(404, other.president().send(request[0], stage.drive().pathIn(other, "/interview-slots") + request[1], body)))
                .isEqualTo(request[1].isEmpty() ? "RECRUITMENT_NOT_FOUND" : "SLOT_NOT_FOUND");
        }
        assertThat(code(403, stage.judge().get(slots))).isEqualTo("FORBIDDEN");
        assertThat(code(422, stage.president().send("POST", slots, slotBody(UUID.randomUUID().toString(), 24, 1, 0)))).isEqualTo("ROUND_NOT_FOUND");
        var invalid = expect(400, stage.president().send("POST", slots, """
            {"roundId": "%s", "startsAt": "%s", "endsAt": "%s", "location": "x", "capacity": 0, "judgeIds": ["%s"]}
            """.formatted(round, Instant.now().minusSeconds(3600), Instant.now().minusSeconds(7200), accountId(stage.president()))));
        assertThat(texts(invalid.path("errors"), "field")).containsExactly("startsAt", "endsAt", "location", "capacity", "judgeIds");
        assertThat(count("select count(*) from recruitment_interview_slot where recruitment_id = ?", stage.drive().uuid())).isEqualTo(1);

        started(created.path("id").asString());
        assertThat(code(422, stage.president().send("PATCH", one, slotBody(null, 24, 1, 0)))).isEqualTo("SLOT_STARTED");
        assertThat(texts(expect(200, stage.president().get(slots)).path(0).path("allowedActions"))).containsExactly("CANCEL");
        jdbc.update("update recruitment set closed_at = now(), close_reason = 'Đóng để thử' where id = ?", stage.drive().uuid());
        assertThat(code(422, stage.president().send("POST", slots, slotBody(round, 24, 1, 0)))).isEqualTo("RECRUITMENT_FINALIZED");
        assertThat(code(422, stage.president().send("PATCH", one, slotBody(null, 24, 1, 0)))).isEqualTo("RECRUITMENT_FINALIZED");
        assertThat(code(422, stage.president().send("POST", one + "/cancellation", "{\"version\": 0}"))).isEqualTo("RECRUITMENT_FINALIZED");
        assertThat(code(409, stage.president().send("PATCH", one, slotBody(null, 24, 1, 9)))).isEqualTo("VERSION_CONFLICT");
        assertThat(code(422, book(stage.first(), stage.firstId(), created.path("id").asString()))).isEqualTo("RECRUITMENT_FINALIZED");
        dissolve(stage.drive().club());
        assertThat(code(422, stage.president().send("POST", slots, slotBody(round, 24, 1, 0)))).isEqualTo("CLUB_DISSOLVED");
        assertThat(code(403, stage.president().get(slots))).isEqualTo("FORBIDDEN");
    }

    @Test
    void applicantChoosesChangesAndLeavesASlotWithoutSeeingOthers() throws Exception {
        var stage = stage(2);
        var full = slot(stage, 1, 24).path("id").asString();
        var roomy = slot(stage, 3, 30).path("id").asString();
        expect(200, book(stage.first(), stage.firstId(), full));
        var mine = "/recruitments/" + stage.drive().id() + "/interview-slots";
        var view = expect(200, stage.second().get(mine));
        assertThat(view.path("round").path("name").asString()).isEqualTo("Phỏng vấn");
        assertThat(view.path("canChange").asBoolean()).isTrue();
        assertThat(texts(view.path("slots"), "seatsLeft")).containsExactly("0", "3");
        assertThat(view.toString()).doesNotContain("Phan Thanh Tú");
        assertThat(texts(myApplication(stage.second()).path("allowedActions"))).containsExactly("WITHDRAW", "BOOK_INTERVIEW");

        assertThat(code(422, book(stage.second(), stage.secondId(), full))).isEqualTo("SLOT_FULL");
        assertThat(expect(200, book(stage.second(), stage.secondId(), roomy)).path("booking").path("slotId").asString()).isEqualTo(roomy);
        expect(200, book(stage.second(), stage.secondId(), roomy));
        assertThat(seats(roomy)).isEqualTo(1);
        var changed = expect(200, book(stage.first(), stage.firstId(), roomy));
        assertThat(texts(changed.path("slots"), "seatsLeft")).containsExactly("1", "1");
        assertThat(seats(full)).isZero();
        assertThat(myApplication(stage.first()).path("interview").path("slotId").asString()).isEqualTo(roomy);
        var leave = "/me/applications/" + stage.secondId() + "/interview-booking/cancellation";
        assertThat(expect(200, stage.second().send("POST", leave, null)).path("booking").isNull()).isTrue();
        assertThat(code(422, stage.second().send("POST", leave, null))).isEqualTo("NO_BOOKING");

        assertThat(code(404, book(stage.waiting(), stage.secondId(), roomy))).isEqualTo("APPLICATION_NOT_FOUND");
        assertThat(code(404, stage.waiting().send("POST", leave, null))).isEqualTo("APPLICATION_NOT_FOUND");
        assertThat(code(404, book(stage.second(), stage.secondId(), "is-none"))).isEqualTo("SLOT_NOT_FOUND");
        assertThat(code(422, book(stage.waiting(), stage.waitingId(), roomy))).isEqualTo("NOT_IN_ROUND");
        assertThat(expect(200, stage.waiting().get(mine)).path("slots")).isEmpty();
        assertThat(code(404, person(stage.drive().club(), "stranger", "Người Lạ").get(mine))).isEqualTo("APPLICATION_NOT_FOUND");
    }

    @Test
    void ownSlotLocksAtItsStartAndWithdrawalFreesTheSeat() throws Exception {
        var stage = stage(2);
        var started = slot(stage, 1, 24).path("id").asString();
        var later = slot(stage, 2, 30).path("id").asString();
        expect(200, book(stage.first(), stage.firstId(), started));
        started(started);
        assertThat(code(422, book(stage.second(), stage.secondId(), started))).isEqualTo("SLOT_STARTED");
        assertThat(code(422, book(stage.first(), stage.firstId(), later))).isEqualTo("BOOKING_LOCKED");
        assertThat(code(422, stage.first().send("POST", "/me/applications/" + stage.firstId() + "/interview-booking/cancellation", null)))
            .isEqualTo("BOOKING_LOCKED");
        var locked = expect(200, stage.first().get("/recruitments/" + stage.drive().id() + "/interview-slots"));
        assertThat(locked.path("canChange").asBoolean()).isFalse();
        assertThat(locked.path("blocker").asString()).isEqualTo("Ca của bạn đã bắt đầu nên không đổi được nữa.");
        assertThat(texts(myApplication(stage.first()).path("allowedActions"))).containsExactly("WITHDRAW");

        expect(200, book(stage.second(), stage.secondId(), later));
        assertThat(seats(later)).isEqualTo(1);
        long version = count("select version from recruitment_application where id = ?", UUID.fromString(stage.secondId()));
        expect(200, stage.second().send("POST", "/me/applications/" + stage.secondId() + "/withdrawal", "{\"version\": " + version + "}"));
        assertThat(seats(later)).isZero();
        dissolve(stage.drive().club());
        assertThat(code(422, book(stage.first(), stage.firstId(), later))).isEqualTo("CLUB_DISSOLVED");
    }

    @Test
    void lastSeatGoesToOnePersonAndTheDatabaseRefusesOverbooking() throws Exception {
        var stage = stage(2);
        var slot = slot(stage, 1, 24).path("id").asString();
        assertThat(together(() -> book(stage.first(), stage.firstId(), slot), () -> book(stage.second(), stage.secondId(), slot)))
            .containsExactlyInAnyOrder(200, 422);
        assertThat(seats(slot)).isEqualTo(1);
        assertThat(count("select count(*) from recruitment_interview_booking where slot_id = ? and released_at is null", UUID.fromString(slot))).isEqualTo(1);
        var loser = count("select count(*) from recruitment_interview_booking where application_id = ?", UUID.fromString(stage.firstId())) == 0
            ? stage.firstId() : stage.secondId();
        assertThatThrownBy(() -> insertBooking(stage, slot, loser)).isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("recruitment_interview_slot_seats_ck");
        var spare = slot(stage, 5, 30).path("id").asString();
        insertBooking(stage, spare, loser);
        assertThatThrownBy(() -> insertBooking(stage, spare, loser)).isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("recruitment_interview_booking_live_uq");
        assertThat(seats(spare)).isEqualTo(1);
    }

    private Stage stage(int inInterview) throws Exception {
        var club = newClub();
        var music = department(club, "Chuyên môn");
        var judge = member(club, "judge", "Phạm Giám Khảo", music, MemberStatus.ACTIVE);
        var drive = openDrive(club, ROUNDS, List.of(judge), new Quota(music, 3));
        var first = person(club, "tu", "Phan Thanh Tú");
        var second = person(club, "dat", "Lý Quốc Đạt");
        var waiting = person(club, "cho", "Hồ Đang Chờ");
        var firstId = apply(drive, first, music);
        var secondId = apply(drive, second, music);
        var waitingId = apply(drive, waiting, music);
        for (var id : List.of(firstId, secondId).subList(0, inInterview)) {
            expect(200, club.president().send("PUT", drive.path("/applications/" + id + "/rounds/" + drive.roundIds().getFirst()),
                "{\"result\": \"PASS\", \"score\": 70, \"note\": \"\", \"version\": 0}"));
        }
        return new Stage(drive, judge, first, firstId, second, secondId, waiting, waitingId);
    }

    private JsonNode slot(Stage stage, int capacity, int hoursAhead, Session... judges) throws Exception {
        var body = slotBody(stage.drive().roundIds().get(1), hoursAhead, capacity, 0);
        if (judges.length > 0) body = body.replace("\"judgeIds\": []", "\"judgeIds\": [\"" + accountId(judges[0]) + "\"]");
        return expect(201, stage.president().send("POST", stage.drive().path("/interview-slots"), body));
    }

    private static String slotBody(String roundId, int hoursAhead, int capacity, long version) {
        var start = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(hoursAhead, ChronoUnit.HOURS);
        return """
            {"roundId": %s, "startsAt": "%s", "endsAt": "%s", "location": "Phòng A101", "capacity": %d, "judgeIds": [], "version": %d}
            """.formatted(quoted(roundId), start, start.plusSeconds(3600), capacity, version);
    }

    private static HttpResponse<String> book(Session applicant, String applicationId, String slotId) throws Exception {
        return applicant.send("PUT", "/me/applications/" + applicationId + "/interview-booking", "{\"slotId\": \"" + slotId + "\"}");
    }

    private JsonNode myApplication(Session applicant) throws Exception {
        return expect(200, applicant.get("/me/applications")).path(0);
    }

    private void started(String slotId) {
        jdbc.update("update recruitment_interview_slot set starts_at = now() - interval '10 minutes', ends_at = now() + interval '50 minutes' where id = ?",
            UUID.fromString(slotId));
    }

    private void insertBooking(Stage stage, String slotId, String applicationId) {
        jdbc.update("""
            insert into recruitment_interview_booking (id, recruitment_id, round_id, slot_id, application_id, booked_at, created_at, updated_at, version)
            values (?, ?, ?, ?, ?, now(), now(), now(), 0)
            """, UUID.randomUUID(), stage.drive().uuid(), UUID.fromString(stage.drive().roundIds().get(1)), UUID.fromString(slotId), UUID.fromString(applicationId));
    }

    private long seats(String slotId) {
        return count("select booked_count from recruitment_interview_slot where id = ?", UUID.fromString(slotId));
    }

    private long inbox(Session person, String title) {
        return count("""
            select count(*) from notification_recipient r join notification n on n.id = r.notification_id where r.account_id = ? and n.title like ?
            """, accountId(person), title);
    }

    private record Stage(Drive drive, Session judge, Session first, String firstId, Session second, String secondId, Session waiting, String waitingId) {
        Session president() {
            return drive.club().president();
        }
    }
}
