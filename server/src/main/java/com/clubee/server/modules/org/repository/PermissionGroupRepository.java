package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.entity.PermissionGroup;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface PermissionGroupRepository extends Repository<PermissionGroup, UUID> {
	PermissionGroup saveAndFlush(PermissionGroup group);
	Optional<PermissionGroup> findByClubIdAndIdAndArchivedAtIsNull(UUID clubId, UUID id);
	List<PermissionGroup> findByClubIdAndArchivedAtIsNull(UUID clubId);
}
