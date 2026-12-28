package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.roster.entity.InvitationKind;
import com.clubee.server.modules.roster.entity.InvitationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InvitationPreviewResponse(
	String token,
	InvitationKind kind,
	InvitationStatus status,
	InvitingClub club,
	PersonRefResponse invitedBy,
	Instant expiresAt,
	LatestMembership myMembership,
	List<String> allowedActions) {

	@Override
	public String toString() {
		return "InvitationPreviewResponse[status=" + status + "]";
	}

	public record InvitingClub(
		UUID id,
		String name,
		String shortName,
		String field,
		String description,
		String logoUrl,
		String coverUrl,
		String contactEmail,
		String contactPhone,
		String contactUrl,
		boolean collectsStudentId) {
	}

	public record LatestMembership(MemberStatus status, MembershipExit exitKind, String rejectionReason) {
	}

}
