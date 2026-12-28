package com.clubee.server.modules.event.api;

import java.util.Set;
import java.util.UUID;

public interface MemberEventDuties {

	Set<UUID> coHostSubcommitteesOf(UUID accountId);

}
