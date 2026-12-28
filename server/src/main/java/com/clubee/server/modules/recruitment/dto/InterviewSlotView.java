package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InterviewSlotView(UUID id, UUID roundId, String roundName, Instant startsAt, Instant endsAt, String location, int capacity, int booked,
        List<PersonName> judges, String status, List<Booking> bookings, List<String> allowedActions, long version) {
    public record Booking(UUID applicationId, PersonName applicant, Instant bookedAt) {
    }
}
