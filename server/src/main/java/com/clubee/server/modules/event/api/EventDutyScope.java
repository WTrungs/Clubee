package com.clubee.server.modules.event.api;

import java.util.UUID;

public record EventDutyScope(
	UUID scopeId,
	UUID clubId,
	UUID eventId,
	String eventName,
	String subcommitteeName,
	EventLifecycle lifecycle,
	UUID leadAccountId) {

	public String title() {
		return subcommitteeName == null ? "Trưởng BTC " + eventName
			: "Trưởng tiểu ban " + subcommitteeName + " (" + eventName + ")";
	}

}
