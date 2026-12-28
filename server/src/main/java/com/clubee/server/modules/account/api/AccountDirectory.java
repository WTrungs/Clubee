package com.clubee.server.modules.account.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface AccountDirectory {

	Map<UUID, PersonName> namesOf(Collection<UUID> accountIds);

	Optional<AccountProfile> profileOf(UUID accountId);

	default boolean isActiveAdministrator(UUID accountId) {
		return false;
	}

	Map<UUID, AccountContact> activeContactsOf(Collection<UUID> accountIds);

	default Optional<UUID> findActiveUserIdByEmail(String email) {
		return Optional.empty();
	}

}
