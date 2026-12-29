package com.clubee.server.modules.event.api;

import java.util.List;
import java.util.UUID;

public record EventScopeInfo(
		String scopeType,
		UUID scopeId,
		String scopeName,
		UUID eventId,
		String eventName,
		String eventStatus,
		boolean readOnly,
		String readOnlyReason,
		UUID leadAccountId,
		List<UUID> memberIds) {

}
