package com.clubee.server.modules.event.entity;

public enum EventRegistrationStatus {
	CONFIRMED,
	WAITLISTED,
	RECONFIRM_PENDING,
	CANCELLED;

	public boolean holdsSeat() {
		return this == CONFIRMED || this == RECONFIRM_PENDING;
	}
}
