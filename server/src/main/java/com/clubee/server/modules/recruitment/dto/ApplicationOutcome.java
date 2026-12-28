package com.clubee.server.modules.recruitment.dto;

import java.time.Instant;
import java.util.UUID;

public record ApplicationOutcome(UUID departmentId, String departmentName, Integer reserveOrder, Instant respondBy) {
}
