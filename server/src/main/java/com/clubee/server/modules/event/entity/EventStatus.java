package com.clubee.server.modules.event.entity;

import java.util.Set;

public enum EventStatus {
	DRAFT,
	PENDING_APPROVAL,
	APPROVED,
	REGISTRATION_OPEN,
	ONGOING,
	ENDED,
	CLOSED,
	CANCELLED;

	public static final Set<EventStatus> STAFF_ACTIVE = Set.of(APPROVED, REGISTRATION_OPEN, ONGOING, ENDED);

	public static final Set<EventStatus> CANCELLABLE = Set.of(DRAFT, PENDING_APPROVAL, APPROVED, REGISTRATION_OPEN);

	public boolean isStaffActive() {
		return STAFF_ACTIVE.contains(this);
	}

	public boolean hasAttendance() {
		return isStaffActive() || this == CLOSED;
	}

	public boolean isCancellable() {
		return CANCELLABLE.contains(this);
	}

	public boolean isLocked() {
		return this == CLOSED || this == CANCELLED;
	}
}
