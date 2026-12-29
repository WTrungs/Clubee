package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recruitment_interview_booking")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InterviewBooking extends BaseEntity {
    @Column(name = "recruitment_id", nullable = false, updatable = false)
    private UUID recruitmentId;
    @Column(name = "round_id", nullable = false, updatable = false)
    private UUID roundId;
    @Column(name = "slot_id", nullable = false, updatable = false)
    private UUID slotId;
    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;
    @Column(name = "booked_at", nullable = false, updatable = false)
    private Instant bookedAt;
    @Column(name = "released_at")
    private Instant releasedAt;

    public static InterviewBooking of(InterviewSlot slot, UUID applicationId, Instant at) {
        var result = new InterviewBooking();
        result.recruitmentId = Objects.requireNonNull(slot.getRecruitmentId());
        result.roundId = Objects.requireNonNull(slot.getRoundId());
        result.slotId = Objects.requireNonNull(slot.getId());
        result.applicationId = Objects.requireNonNull(applicationId);
        result.bookedAt = Objects.requireNonNull(at);
        return result;
    }

    public void release(Instant at) {
        if (releasedAt != null) throw new IllegalStateException("Interview booking already released");
        releasedAt = Objects.requireNonNull(at);
    }
}
