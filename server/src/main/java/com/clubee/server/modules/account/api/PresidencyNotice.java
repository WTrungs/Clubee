package com.clubee.server.modules.account.api;

import java.util.Collection;
import java.util.UUID;

public interface PresidencyNotice {
	void transferred(UUID clubId, UUID successorId, Collection<UUID> recipients);
}
