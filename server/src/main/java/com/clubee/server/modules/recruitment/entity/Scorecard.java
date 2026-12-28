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
@Table(name = "recruitment_scorecard")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Scorecard extends BaseEntity {
    @Column(name = "recruitment_id", nullable = false, updatable = false)
    private UUID recruitmentId;
    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;
    @Column(name = "round_id", nullable = false, updatable = false)
    private UUID roundId;
    @Column(name = "round_name", nullable = false, updatable = false, length = 80)
    private String roundName;
    @Column(name = "judge_id", nullable = false, updatable = false)
    private UUID judgeId;
    @Column(name = "judge_name", nullable = false, updatable = false, length = 100)
    private String judgeName;
    @Column(nullable = false, updatable = false)
    private boolean related;
    @Column(name = "relation_note", nullable = false, updatable = false, length = 500)
    private String relationNote;
    @Column(name = "declared_at", nullable = false, updatable = false)
    private Instant declaredAt;
    @Convert(converter = CriterionScoresConverter.class)
    @Column(nullable = false, columnDefinition = "TEXT")
    private List<CriterionScore> scores;
    @Column(nullable = false, length = 1000)
    private String comment;
    @Enumerated(EnumType.STRING)
    @Column(length = 8)
    private ScorecardConclusion conclusion;
    @Column(name = "submitted_at")
    private Instant submittedAt;

    public static Scorecard declare(RecruitmentApplication application, UUID roundId, String roundName, PersonName judge, boolean related,
            String relationNote, Instant at) {
        var result = new Scorecard();
        result.recruitmentId = Objects.requireNonNull(application.getRecruitmentId());
        result.applicationId = Objects.requireNonNull(application.getId());
        result.roundId = Objects.requireNonNull(roundId);
        result.roundName = Objects.requireNonNull(roundName);
        result.judgeId = Objects.requireNonNull(judge.id());
        result.judgeName = Objects.requireNonNull(judge.fullName());
        result.related = related;
        result.relationNote = Objects.requireNonNull(relationNote);
        result.declaredAt = Objects.requireNonNull(at);
        result.scores = List.of();
        result.comment = "";
        return result;
    }

    public void submit(List<CriterionScore> scores, String comment, ScorecardConclusion conclusion, Instant at) {
        if (related) throw new IllegalStateException("A related judge cannot score this application");
        if (scores.isEmpty()) throw new IllegalArgumentException("Scorecard needs scores");
        this.scores = List.copyOf(scores);
        this.comment = Objects.requireNonNull(comment);
        this.conclusion = Objects.requireNonNull(conclusion);
        this.submittedAt = Objects.requireNonNull(at);
    }

    public boolean submitted() {
        return submittedAt != null;
    }
}
