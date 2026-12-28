package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recruitment_judge")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitmentJudge extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "recruitment_id", nullable = false, updatable = false)
    private UUID recruitmentId;
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;
    @Column(name = "assigned_by", nullable = false, updatable = false)
    private UUID assignedBy;
    @Column(name = "ended_at")
    private Instant endedAt;

    public static RecruitmentJudge assign(UUID clubId, UUID recruitmentId, UUID accountId, UUID actorId) {
        var result = new RecruitmentJudge();
        result.clubId = java.util.Objects.requireNonNull(clubId);
        result.recruitmentId = java.util.Objects.requireNonNull(recruitmentId);
        result.accountId = java.util.Objects.requireNonNull(accountId);
        result.assignedBy = java.util.Objects.requireNonNull(actorId);
        return result;
    }

    public void finish(Instant now) {
        if (endedAt != null) throw new IllegalStateException("Judge assignment already ended");
        endedAt = java.util.Objects.requireNonNull(now);
    }
}
