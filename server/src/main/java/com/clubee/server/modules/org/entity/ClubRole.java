package com.clubee.server.modules.org.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.org.api.PositionRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "org_club_role")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClubRole extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Enumerated(EnumType.STRING)
	@Column(name = "template_key", nullable = false, length = 30, updatable = false)
	private PositionRole templateKey;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(name = "role_level", nullable = false)
	private int level;

	@Enumerated(EnumType.STRING)
	@Column(name = "scope_type", nullable = false, length = 20)
	private ScopeType scopeType;

	@Column(nullable = false, length = 20)
	private String color;

	public static ClubRole template(UUID clubId, PositionRole key, int level, ScopeType scope, String color) {
		ClubRole role = new ClubRole();
		role.clubId = clubId;
		role.templateKey = key;
		role.name = key.title();
		role.level = level;
		role.scopeType = scope;
		role.color = color;
		return role;
	}

}
