package com.clubee.server.modules.account.dto;

import java.time.Instant;

public record PasswordResetLinkResponse(Status status, String emailHint, Instant expiresAt) {

	public enum Status {

		VALID,
		EXPIRED,
		USED

	}

}
