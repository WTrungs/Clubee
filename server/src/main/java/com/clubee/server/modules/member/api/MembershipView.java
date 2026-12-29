package com.clubee.server.modules.member.api;

import java.time.LocalDate;
import java.util.UUID;

public record MembershipView(UUID id, UUID clubId, UUID accountId, MemberStatus status, LocalDate joinedOn,
		UUID mainDepartmentId) {

	public MembershipView(UUID id, UUID clubId, UUID accountId, MemberStatus status, LocalDate joinedOn) {
		this(id, clubId, accountId, status, joinedOn, null);
	}

	public boolean canAccessClub() {
		return status.onRoster();
	}

}
