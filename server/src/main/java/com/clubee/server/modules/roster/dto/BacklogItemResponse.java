package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.roster.entity.BacklogAction;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.entity.BacklogStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record BacklogItemResponse(
	UUID id,
	BacklogKind kind,
	PersonRefResponse formerMember,
	BacklogStatus status,
	String title,
	TaskView task,
	PositionView position,
	LoanView loan,
	Resolution resolution,
	String resolvedNote,
	String appointBlockedReason,
	Instant createdAt,
	List<BacklogAction> allowedActions,
	long version,
	boolean actionRequired) {

	public record TaskView(String scopeName, String eventName, String status, Instant dueAt, boolean overdue,
		PersonRefResponse counterpart) {
	}

	public record PositionView(PositionRole role, String scopeName, String eventName) {
	}

	public record LoanView(UUID loanId, LocalDate dueOn, boolean overdue) {
	}

	public record Resolution(BacklogAction action, PersonRefResponse person, String reason, PersonRefResponse by,
		Instant at) {
	}

}
