package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.UUID;

public record EventProgram(UUID id, String name, Instant startAt, Instant endAt) {
}
