package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recruitment_interview_slot")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InterviewSlot extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "recruitment_id", nullable = false, updatable = false)
    private UUID recruitmentId;
    @Column(name = "round_id", nullable = false, updatable = false)
    private UUID roundId;
    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;
    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;
    @Column(nullable = false, length = 200)
    private String location;
    @Column(nullable = false)
    private int capacity;
    @Convert(converter = SlotJudgesConverter.class)
    @Column(nullable = false, columnDefinition = "TEXT")
    private List<PersonName> judges;
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;
    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    public static InterviewSlot create(Recruitment recruitment, UUID roundId, UUID actorId) {
        var result = new InterviewSlot();
        result.clubId = Objects.requireNonNull(recruitment.getClubId());
        result.recruitmentId = Objects.requireNonNull(recruitment.getId());
        result.roundId = Objects.requireNonNull(roundId);
        result.createdBy = Objects.requireNonNull(actorId);
        return result;
    }

    public InterviewSlot arrange(Instant startsAt, Instant endsAt, String location, int capacity, List<PersonName> judges) {
        if (cancelledAt != null || !endsAt.isAfter(startsAt) || capacity < 1) throw new IllegalArgumentException("Invalid interview slot");
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.location = Objects.requireNonNull(location);
        this.capacity = capacity;
        this.judges = List.copyOf(judges);
        return this;
    }

    public void cancel(Instant at) {
        if (cancelledAt != null) throw new IllegalStateException("Interview slot already cancelled");
        cancelledAt = Objects.requireNonNull(at);
    }

    public boolean cancelled() {
        return cancelledAt != null;
    }

    public boolean startedAt(Instant now) {
        return !now.isBefore(startsAt);
    }
}
