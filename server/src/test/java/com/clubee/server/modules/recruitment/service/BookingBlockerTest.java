package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BookingBlockerTest {
    private static final Instant START = Instant.parse("2026-12-28T10:00:00Z");
    private final UUID round = UUID.randomUUID();
    private final InterviewSlot slot = InterviewSlot.create(RecruitmentSamples.recruitment(), round, UUID.randomUUID())
        .arrange(START, START.plusSeconds(3600), "Phòng A101", 1, List.of());

    @Test
    void firstReasonWins() {
        assertThat(BookingBlocker.of(true, RecruitmentStatus.RESULTS, null, null, START)).contains(BookingBlocker.DISSOLVED);
        assertThat(BookingBlocker.of(false, RecruitmentStatus.RESULTS, null, null, START)).contains(BookingBlocker.FINALIZED);
        assertThat(BookingBlocker.of(false, RecruitmentStatus.CLOSED, round, null, START)).contains(BookingBlocker.FINALIZED);
        assertThat(BookingBlocker.of(false, RecruitmentStatus.REVIEWING, null, null, START)).contains(BookingBlocker.NOT_IN_ROUND);
    }

    @Test
    void ownSlotLocksFromItsStart() {
        assertThat(BookingBlocker.of(false, RecruitmentStatus.OPEN, round, slot, START.minusSeconds(1))).isEmpty();
        assertThat(BookingBlocker.of(false, RecruitmentStatus.OPEN, round, slot, START)).contains(BookingBlocker.STARTED);
        assertThat(BookingBlocker.of(false, RecruitmentStatus.OPEN, round, null, START)).isEmpty();
    }
}
