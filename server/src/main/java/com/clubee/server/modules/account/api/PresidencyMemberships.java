package com.clubee.server.modules.account.api;

import java.util.List;
import java.util.UUID;

public interface PresidencyMemberships {
	boolean isOfficial(UUID clubId, UUID accountId);
	List<UUID> officialAccounts(UUID clubId);
	List<UUID> clubAccounts(UUID clubId);
}
