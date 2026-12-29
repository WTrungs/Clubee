package com.clubee.server.modules.member.api;

import java.time.LocalDate;
import java.util.UUID;

public interface MembershipProvisioning {

	MembershipView addFounder(UUID clubId, UUID accountId, LocalDate joinedOn);

	UUID createIfMissing(MembershipSeed seed);

}
