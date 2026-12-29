package com.clubee.server.modules.event.api;

import java.time.Instant;
import java.util.UUID;

public record SessionSlot(UUID accountId, UUID clubId, String title, Instant startAt, Instant endAt) {
}
