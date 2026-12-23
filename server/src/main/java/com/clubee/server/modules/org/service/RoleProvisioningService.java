package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RoleProvisioningService {

	private final ClubRoleRepository roles;

	private final ClubRolePermissionRepository permissions;

	RoleProvisioningService(ClubRoleRepository roles, ClubRolePermissionRepository permissions) {
		this.roles = roles;
		this.permissions = permissions;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	void initialize(UUID clubId) {
		for (RoleTemplates.Template template : RoleTemplates.ALL) {
			ClubRole role = roles.saveAndFlush(ClubRole.template(clubId, template.key(), template.level(),
				template.scope(), template.color()));
			for (String permission : template.permissions()) {
				permissions.save(ClubRolePermission.of(role.getId(), permission));
			}
		}
	}

}
