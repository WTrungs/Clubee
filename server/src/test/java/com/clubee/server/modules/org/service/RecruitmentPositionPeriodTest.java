package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RecruitmentPositionPeriodTest {
    @Test
    void futureAssignmentsAreListedButEffectiveOnlyWithinInclusiveDates() {
        var day = LocalDate.of(2026, 12, 29);
        var position = position(day);
        ReflectionTestUtils.setField(position, "endOn", day.plusDays(1));
        assertThat(RecruitmentPositionPeriod.listed(position, day.minusDays(1))).isTrue();
        assertThat(RecruitmentPositionPeriod.effective(position, day.minusDays(1))).isFalse();
        assertThat(RecruitmentPositionPeriod.effective(position, day)).isTrue();
        assertThat(RecruitmentPositionPeriod.effective(position, day.plusDays(1))).isTrue();
        assertThat(RecruitmentPositionPeriod.listed(position, day.plusDays(2))).isFalse();
    }

    @Test
    void revokedAssignmentsNeverBecomeEffectiveAgain() {
        var day = LocalDate.of(2026, 12, 29);
        var position = position(day);
        position.finishRecruitment(day, Instant.parse("2026-12-28T17:00:00Z"), "Gỡ phân công");
        assertThat(RecruitmentPositionPeriod.listed(position, day)).isFalse();
        assertThat(RecruitmentPositionPeriod.effective(position, day.plusDays(1))).isFalse();
    }

    private PositionAssignment position(LocalDate day) {
        var club = UUID.randomUUID();
        var role = ClubRole.template(club, PositionRole.JUDGE, 5, ScopeType.RECRUITMENT, "violet");
        ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
        return PositionAssignment.judge(club, UUID.randomUUID(), role, UUID.randomUUID(), day, UUID.randomUUID());
    }
}
