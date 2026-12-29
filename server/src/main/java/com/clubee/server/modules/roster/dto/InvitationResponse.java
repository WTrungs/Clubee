package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.roster.entity.InvitationKind;
import com.clubee.server.modules.roster.entity.InvitationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InvitationResponse(
	UUID id,
	InvitationKind kind,
	String token,
	String email,
	InvitationStatus status,
	PersonRefResponse createdBy,
	Instant createdAt,
	Instant expiresAt,
	Instant revokedAt,
	PersonRefResponse revokedBy,
	int useCount,
	List<String> allowedActions,
	long version) {

	@Override
	public String toString() {
		return "InvitationResponse[id=" + id + "]";
	}

}
