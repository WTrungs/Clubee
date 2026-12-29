package com.clubee.server.modules.club.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OpenActivitySource {

	OpenActivityType type();

	List<? extends OpenActivity> open(Collection<UUID> clubIds);

}
