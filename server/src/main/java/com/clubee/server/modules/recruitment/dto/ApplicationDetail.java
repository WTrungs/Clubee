package com.clubee.server.modules.recruitment.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.Instant;
import java.util.List;

public record ApplicationDetail(@JsonUnwrapped ApplicationSummary summary, ApplicantHistory history, List<ApplicationAnswer> answers,
        String studentId, String facultyName, String className, Instant withdrawnAt) {
    @Override
    public String toString() {
        return "ApplicationDetail[id=" + summary.id() + "]";
    }
}
