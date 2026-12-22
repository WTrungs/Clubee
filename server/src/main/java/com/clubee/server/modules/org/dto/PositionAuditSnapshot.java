package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.LocalDate;
import java.util.UUID;

public record PositionAuditSnapshot(UUID termId, String kind, LocalDate effectiveOn, PositionResponse position, PersonName actor) {
}
