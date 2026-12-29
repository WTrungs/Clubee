package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.AdvanceLineStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdvanceLineResponse(UUID id, long amount, String description, LocalDate spentOn,
	List<FileRefResponse> attachments, AdvanceLineStatus status, Instant submittedAt, PersonRefResponse decidedBy,
	Instant decidedAt, String note) {
}
