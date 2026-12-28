package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MyApplication(UUID id, RecruitmentRef recruitment, ApplicationStatus status, List<DepartmentChoice> choices,
        List<ApplicationAnswer> answers, String studentId, Instant submittedAt, Instant withdrawnAt, ApplicationOutcome outcome,
        InterviewBookingRef interview, List<String> allowedActions, long version) {
    @Override
    public String toString() {
        return "MyApplication[id=" + id + "]";
    }

    public record RecruitmentRef(UUID id, String name, UUID clubId, String clubName, Instant closesAt, RecruitmentStatus status) {
    }
}
