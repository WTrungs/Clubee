package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ApplicationSummary(UUID id, PersonName applicant, ApplicationStatus status, List<DepartmentChoice> choices, Instant submittedAt,
        UUID currentRoundId, List<RoundResultView> roundResults, int totalScore, ApplicationOutcome outcome, PriorHistory priorHistory,
        List<InterviewBookingRef> interviews, long version, boolean actionRequired) {
    public record PriorHistory(int applications, boolean eliminated, boolean formerMember) {
    }
}
