package com.clubee.server.modules.club.api;

import java.util.Optional;
import java.util.UUID;

public interface ClubMembershipPolicyQuery {

	Optional<ClubMembershipPolicy> find(UUID clubId);

	Optional<ClubPublicInfo> findPublicInfo(UUID clubId, boolean member);

}
