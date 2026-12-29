package com.clubee.server.modules.event.dto;

import java.time.Instant;

public record ScheduleConflictResponse(String kind, String title, Instant startAt, Instant endAt) {
}
