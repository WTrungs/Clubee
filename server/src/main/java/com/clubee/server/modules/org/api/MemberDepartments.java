package com.clubee.server.modules.org.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface MemberDepartments {

	Map<UUID, String> namesOf(UUID clubId, Collection<UUID> accountIds);

}
