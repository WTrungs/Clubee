package com.clubee.server.modules.club.api;

import java.util.Set;
import java.util.UUID;

public interface ClubActionSource {

	Set<ClubAction> actionsFor(UUID clubId, UUID accountId);

}
