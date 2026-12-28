package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DepartmentRepository extends Repository<Department, UUID> {
	Department saveAndFlush(Department department);
	List<Department> findByClubId(UUID clubId);
	List<Department> findByClubIdAndIdIn(UUID clubId, Collection<UUID> ids);
	List<Department> findByClubIdInAndIdIn(Collection<UUID> clubIds, Collection<UUID> ids);
	List<Department> findByClubIdAndStatus(UUID clubId, DepartmentStatus status);
	Optional<Department> findByIdAndClubId(UUID id, UUID clubId);
}
