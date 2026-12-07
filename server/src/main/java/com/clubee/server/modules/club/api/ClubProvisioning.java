package com.clubee.server.modules.club.api;

import java.util.UUID;

public interface ClubProvisioning {

	boolean createIfMissing(UUID founderAccountId, NewClub club);

}
