package com.clubee.server.modules.club.api;

import java.util.Optional;
import java.util.UUID;

public interface ClubDirectoryQuery {

	Optional<ClubSummaryRef> findActiveClub(UUID clubId);

	Optional<ClubBrand> findBrand(UUID clubId);

}
