package com.clubee.server.modules.account.dto;

import java.time.Instant;
import java.util.Map;

public record AdminMetrics(int clubCount, Map<String, Long> accounts, long activeLast30Days,
		Long systemErrorsLast24h, Instant errorObservationStartedAt, Instant generatedAt) {
}
