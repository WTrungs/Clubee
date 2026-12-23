package com.clubee.server.modules.org.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface DepartmentTaskQuery {

	Map<UUID, DepartmentTaskCounts> countsOf(UUID clubId, Collection<UUID> departmentIds);

}
