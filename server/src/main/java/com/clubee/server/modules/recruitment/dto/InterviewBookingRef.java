package com.clubee.server.modules.recruitment.dto;

import java.time.Instant;
import java.util.UUID;

public record InterviewBookingRef(UUID roundId, String roundName, UUID slotId, Instant startsAt, Instant endsAt, String location) {
}
