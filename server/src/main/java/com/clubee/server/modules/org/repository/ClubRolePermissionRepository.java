package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.entity.ClubRolePermission;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ClubRolePermissionRepository extends Repository<ClubRolePermission, UUID> {

	ClubRolePermission save(ClubRolePermission permission);

	List<ClubRolePermission> findByRoleIdIn(Collection<UUID> roleIds);

}
