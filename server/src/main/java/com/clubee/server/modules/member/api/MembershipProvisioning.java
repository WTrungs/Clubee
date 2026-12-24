package com.clubee.server.modules.member.api;

import java.time.LocalDate;
import java.util.UUID;

public interface MembershipProvisioning {

	MembershipView addFounder(UUID clubId, UUID accountId, LocalDate joinedOn);

	UUID createIfMissing(UUID clubId, UUID accountId, MemberStatus status, LocalDate joinedOn, LocalDate leftOn,
		UUID mainDepartmentId);

}
