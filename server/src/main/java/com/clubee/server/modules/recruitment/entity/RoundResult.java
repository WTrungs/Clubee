package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recruitment_round_result")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoundResult extends BaseEntity {
    @Column(name = "recruitment_id", nullable = false, updatable = false)
    private UUID recruitmentId;
    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;
    @Column(name = "round_id", nullable = false, updatable = false)
    private UUID roundId;
    @Column(name = "round_name", nullable = false, updatable = false, length = 80)
    private String roundName;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4)
    private RoundOutcome outcome;
    @Column
    private Integer score;
    @Column(nullable = false, length = 1000)
    private String note;
    @Column(name = "reviewed_by", nullable = false)
    private UUID reviewedBy;
    @Column(name = "reviewer_name", nullable = false, length = 100)
    private String reviewerName;
    @Column(name = "reviewed_at", nullable = false)
    private Instant reviewedAt;

    public static RoundResult of(RecruitmentApplication application, UUID roundId, String roundName) {
        var result = new RoundResult();
        result.recruitmentId = Objects.requireNonNull(application.getRecruitmentId());
        result.applicationId = Objects.requireNonNull(application.getId());
        result.roundId = Objects.requireNonNull(roundId);
        result.roundName = Objects.requireNonNull(roundName);
        return result;
    }

    public RoundResult decide(RoundOutcome outcome, Integer score, String note, PersonName reviewer, Instant at) {
        if ((outcome == RoundOutcome.PASS) != (score != null)) throw new IllegalArgumentException("Only a passed round has a score");
        this.outcome = Objects.requireNonNull(outcome);
        this.score = score;
        this.note = Objects.requireNonNull(note);
        this.reviewedBy = Objects.requireNonNull(reviewer.id());
        this.reviewerName = Objects.requireNonNull(reviewer.fullName());
        this.reviewedAt = Objects.requireNonNull(at);
        return this;
    }

    public boolean passed() {
        return outcome == RoundOutcome.PASS;
    }
}
