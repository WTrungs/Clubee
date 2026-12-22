package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.entity.Department;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DepartmentRepository extends Repository<Department, UUID> {
	Department saveAndFlush(Department department);
	List<Department> findByClubIdAndIdIn(UUID clubId, Collection<UUID> ids);
}
