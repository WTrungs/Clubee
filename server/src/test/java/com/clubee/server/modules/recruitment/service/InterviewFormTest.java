package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.recruitment.dto.InterviewSlotRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InterviewFormTest {
    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");
    private final UUID judge = UUID.randomUUID();

    @Test
    void readsOffsetsAndTrimsLocation() {
        var form = parse("2026-12-29T18:00:00+07:00", "2026-12-29T19:00:00+07:00", "  Phòng A101 ", "2", List.of(judge.toString(), judge.toString()), null);
        assertThat(form.errors()).isEmpty();
        assertThat(form.startsAt()).isEqualTo(Instant.parse("2026-12-29T11:00:00Z"));
        assertThat(form.location()).isEqualTo("Phòng A101");
        assertThat(form.capacity()).isEqualTo(2);
        assertThat(form.judgeIds()).containsExactly(judge);
    }

    @Test
    void reportsEveryFieldInOrder() {
        assertThat(fields(parse("2026-12-27T08:00:00Z", "2026-12-27T07:00:00Z", "x", "0", List.of(UUID.randomUUID().toString()), null)))
            .containsExactly("startsAt", "endsAt", "location", "capacity", "judgeIds");
        assertThat(fields(parse("+999999999-01-01T00:00:00Z", "+999999999-01-01T01:00:00Z", "Phòng A101", "1", List.of(), null)))
            .containsExactly("startsAt", "endsAt");
        assertThat(fields(parse("mai", null, null, null, null, null))).containsExactly("startsAt", "endsAt", "location", "capacity");
        assertThat(fields(parse("2026-12-29T18:00:00Z", "2026-12-29T19:00:00Z", "Phòng A101", "1.5", List.of("u-bao"), null)))
            .containsExactly("capacity", "judgeIds");
    }

    @Test
    void slotLastsAtMostEightHours() {
        assertThat(parse("2026-12-29T08:00:00Z", "2026-12-29T16:00:00Z", "Phòng A101", "50", List.of(), null).errors()).isEmpty();
        assertThat(parse("2026-12-29T08:00:00Z", "2026-12-29T16:00:01Z", "Phòng A101", "50", List.of(), null).errors())
            .containsExactly(new FieldErrorDetail("endsAt", "Một ca dài tối đa 8 giờ."));
    }

    @Test
    void unchangedStartIsNotCheckedAgainstNow() {
        var start = "2026-12-28T09:00:00Z";
        assertThat(parse(start, "2026-12-28T11:00:00Z", "Phòng A101", "1", List.of(), Instant.parse(start)).errors()).isEmpty();
        assertThat(fields(parse(start, "2026-12-28T11:00:00Z", "Phòng A101", "1", List.of(), NOW))).containsExactly("startsAt");
    }

    private InterviewForm parse(String startsAt, String endsAt, String location, String capacity, List<String> judges, Instant currentStart) {
        return InterviewForm.parse(new InterviewSlotRequest(null, startsAt, endsAt, location, capacity == null ? null : new BigDecimal(capacity), judges, null),
            currentStart, Set.of(judge), NOW);
    }

    private static List<String> fields(InterviewForm form) {
        return form.errors().stream().map(FieldErrorDetail::field).toList();
    }
}
