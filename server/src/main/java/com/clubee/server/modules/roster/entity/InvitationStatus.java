package com.clubee.server.modules.roster.entity;

import java.util.Arrays;
import java.util.Optional;

public enum InvitationStatus {

	ACTIVE, EXPIRED, REVOKED, USED;

	public static Optional<InvitationStatus> parse(String value) {
		return Arrays.stream(values()).filter(status -> status.name().equals(value)).findFirst();
	}

}
