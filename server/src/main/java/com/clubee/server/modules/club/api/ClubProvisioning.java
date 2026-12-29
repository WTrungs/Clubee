package com.clubee.server.modules.club.api;

import java.util.Optional;
import java.util.UUID;

public interface ClubProvisioning {

	boolean createIfMissing(UUID founderAccountId, NewClub club);

	Optional<UUID> findIdByName(String name);

	boolean hasLogo(UUID clubId);

	boolean hasCover(UUID clubId);

	void attachImages(UUID clubId, UUID logoFileId, UUID coverFileId);

}
