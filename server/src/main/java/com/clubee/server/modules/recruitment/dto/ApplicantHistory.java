package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.RoundOutcome;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ApplicantHistory(List<PriorApplication> applications, List<PriorMembership> memberships) {
    public record PriorApplication(UUID id, RecruitmentRef recruitment, Instant submittedAt, ApplicationStatus status,
            List<PriorRoundResult> roundResults, int totalScore, String eliminationNote, ApplicationOutcome outcome) {
    }

    public record RecruitmentRef(UUID id, String name) {
    }

    public record PriorRoundResult(String roundName, RoundOutcome result, Integer score, String note) {
    }

    public record PriorMembership(LocalDate joinedOn, LocalDate leftOn, MembershipExit exitKind, String reason) {
    }
}
