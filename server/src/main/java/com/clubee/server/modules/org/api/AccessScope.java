package com.clubee.server.modules.org.api;

import java.util.Objects;
import java.util.UUID;

public record AccessScope(Kind kind, UUID id, UUID eventId) {

	public enum Kind {
		CLUB, DEPARTMENT, EVENT, SUBCOMMITTEE
	}

	private static final AccessScope CLUB = new AccessScope(Kind.CLUB, null, null);

	public AccessScope {
		Objects.requireNonNull(kind, "kind");
		boolean consistent = switch (kind) {
			case CLUB -> id == null && eventId == null;
			case DEPARTMENT -> id != null && eventId == null;
			case EVENT -> id != null && id.equals(eventId);
			case SUBCOMMITTEE -> id != null && eventId != null && !id.equals(eventId);
		};
		if (!consistent) {
			throw new IllegalArgumentException("Inconsistent access scope: " + kind);
		}
	}

	public static AccessScope club() {
		return CLUB;
	}

	public static AccessScope department(UUID departmentId) {
		return new AccessScope(Kind.DEPARTMENT, departmentId, null);
	}

	public static AccessScope event(UUID eventId) {
		return new AccessScope(Kind.EVENT, eventId, eventId);
	}

	public static AccessScope subcommittee(UUID subcommitteeId, UUID eventId) {
		return new AccessScope(Kind.SUBCOMMITTEE, subcommitteeId, eventId);
	}

}
