package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recruitment_application")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitmentApplication extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "recruitment_id", nullable = false, updatable = false)
    private UUID recruitmentId;
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;
    @Column(name = "applicant_name", nullable = false, updatable = false, length = 100)
    private String applicantName;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;
    @Convert(converter = DepartmentChoicesConverter.class)
    @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
    private List<DepartmentChoice> choices;
    @Convert(converter = SavedAnswersConverter.class)
    @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
    private List<SavedAnswer> answers;
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;
    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;
    @Column(name = "review_revision", nullable = false)
    private long reviewRevision;

    public static RecruitmentApplication submit(Recruitment recruitment, UUID accountId, String applicantName,
            List<DepartmentChoice> choices, List<SavedAnswer> answers, Instant at) {
        if (choices.isEmpty()) throw new IllegalArgumentException("Application needs a department choice");
        var result = new RecruitmentApplication();
        result.clubId = Objects.requireNonNull(recruitment.getClubId());
        result.recruitmentId = Objects.requireNonNull(recruitment.getId());
        result.accountId = Objects.requireNonNull(accountId);
        result.applicantName = Objects.requireNonNull(applicantName);
        result.choices = List.copyOf(choices);
        result.answers = List.copyOf(answers);
        result.submittedAt = Objects.requireNonNull(at);
        result.status = ApplicationStatus.SUBMITTED;
        return result;
    }

    public boolean chose(UUID departmentId) {
        return choices.stream().anyMatch(choice -> choice.departmentId().equals(departmentId));
    }

    public void reviewed(RoundOutcome outcome) {
        if (status != ApplicationStatus.SUBMITTED && status != ApplicationStatus.ELIMINATED) {
            throw new IllegalStateException("Application is not under review");
        }
        status = outcome == RoundOutcome.PASS ? ApplicationStatus.SUBMITTED : ApplicationStatus.ELIMINATED;
        reviewRevision++;
    }

    public void withdraw(Instant at) {
        if (status != ApplicationStatus.SUBMITTED) throw new IllegalStateException("Only submitted applications can be withdrawn");
        status = ApplicationStatus.WITHDRAWN;
        withdrawnAt = Objects.requireNonNull(at);
    }
}
