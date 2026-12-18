package com.clubee.server.modules.account.api;

import java.util.Optional;
import java.util.UUID;

public interface AccountProvisioning {

	boolean createIfMissing(NewAccount account);

	Optional<UUID> findIdByEmail(String email);

}
