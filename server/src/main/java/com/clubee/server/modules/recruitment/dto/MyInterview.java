package com.clubee.server.modules.recruitment.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MyInterview(UUID applicationId, RecruitmentRequest.Round round, List<Option> slots, InterviewBookingRef booking, boolean canChange,
        String blocker) {
    public record Option(UUID id, Instant startsAt, Instant endsAt, String location, int seatsLeft, boolean full, boolean started, boolean mine) {
    }
}
