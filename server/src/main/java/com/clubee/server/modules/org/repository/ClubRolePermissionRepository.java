package com.clubee.server.modules.org.repository;

import com.clubee.server.modules.org.entity.ClubRolePermission;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClubRolePermissionRepository extends Repository<ClubRolePermission, UUID> {

	ClubRolePermission save(ClubRolePermission permission);

	@Query("select p from ClubRolePermission p where p.roleId in :roleIds and p.enabled = true")
	List<ClubRolePermission> findByRoleIdIn(@Param("roleIds") Collection<UUID> roleIds);

	List<ClubRolePermission> findByRoleId(UUID roleId);

}
