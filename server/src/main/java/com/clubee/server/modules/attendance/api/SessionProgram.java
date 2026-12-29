package com.clubee.server.modules.attendance.api;

import java.time.Instant;
import java.util.UUID;

public record SessionProgram(UUID id, String title, Instant startAt, Instant endAt) {
}
