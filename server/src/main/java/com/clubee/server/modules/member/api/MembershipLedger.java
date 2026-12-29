package com.clubee.server.modules.member.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MembershipLedger {

	MembershipRecord request(UUID clubId, UUID accountId, String introduction, UUID invitationId,
		Instant at);

	MembershipRecord admit(UUID clubId, UUID accountId, MemberStatus status, MainDepartment department,
		MembershipChange change);

	MembershipRecord approve(UUID membershipId, MemberStatus status, MainDepartment department, MembershipChange change);

	MembershipRecord changeStatus(UUID membershipId, MemberStatus status, MembershipChange change);

	MembershipRecord leave(UUID membershipId, MembershipExit exitKind, MembershipChange change);

	MembershipRecord transfer(UUID membershipId, MainDepartment department, MembershipChange change);

	List<MemberInfoEntry> updateInfo(UUID membershipId, MemberInfo info, UUID actorId, Instant at);

}
