package com.clubee.server.modules.account.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface AccountProfileQuery {

	Map<UUID, AccountProfile> profilesOf(Collection<UUID> accountIds);

	Optional<UUID> findIdByEmail(String email);

}
