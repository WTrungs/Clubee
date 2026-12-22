package com.clubee.server.modules.org.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "org_role_permission")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClubRolePermission extends BaseEntity {

	@Column(name = "role_id", nullable = false, updatable = false)
	private UUID roleId;

	@Column(name = "permission_code", nullable = false, length = 20, updatable = false)
	private String permissionCode;

	@Column(nullable = false)
	private boolean enabled = true;

	public void changeEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public static ClubRolePermission of(UUID roleId, String permissionCode) {
		ClubRolePermission permission = new ClubRolePermission();
		permission.roleId = roleId;
		permission.permissionCode = permissionCode;
		return permission;
	}

}
