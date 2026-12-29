package com.clubee.server.modules.finance.api;

import java.time.Instant;
import java.util.UUID;

public record FundEvent(UUID id, String name, String status, Instant startAt, boolean ended, boolean cancelled) {
}
