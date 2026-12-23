package com.clubee.server.modules.contribution.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface ContributionProvisioning {

	UUID ensureRuleSet(UUID clubId, int sequence, UUID createdBy, Instant effectiveFrom, int attendancePresent,
		int attendanceLate, int attendanceExcused, int attendanceAbsent, int taskDone, int taskLatePenalty,
		int roleEventLead, int roleSubcommitteeLead, int roleMember, int roleCollaborator);

	void addAutomaticIfMissing(UUID clubId, UUID accountId, String source, ContributionRefType refType, UUID refId,
		LocalDate refDay, String refLabel, String detail, int points, UUID ruleSetId, Instant recordedAt);

	void addManualIfMissing(UUID clubId, UUID accountId, int points, String reason, UUID adjustedBy, Instant recordedAt);

}
