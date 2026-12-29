package com.clubee.server.modules.org.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentQuery {

	Optional<DepartmentView> find(UUID clubId, UUID departmentId);

	List<DepartmentView> findActive(UUID clubId);

	List<ClubDepartment> findAll(UUID clubId);

	Map<UUID, PositionRole> leadsOf(UUID clubId, UUID departmentId);

}
