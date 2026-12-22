package com.clubee.server.modules.account.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface AccountDirectory {

	Map<UUID, PersonName> namesOf(Collection<UUID> accountIds);

	Map<UUID, AccountContact> activeContactsOf(Collection<UUID> accountIds);

	default Optional<UUID> findActiveUserIdByEmail(String email) {
		return Optional.empty();
	}

}
