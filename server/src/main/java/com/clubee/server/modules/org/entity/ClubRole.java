package com.clubee.server.modules.org.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.org.api.PositionRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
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
	@Column(name = "template_key", length = 30, updatable = false)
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

	@Column(name = "created_by", updatable = false)
	private UUID createdBy;

	@Column(name = "archived_at")
	private Instant archivedAt;

	@Column(name = "configuration_revision", nullable = false)
	private long configurationRevision;

	@Column(name = "valid_from")
	private LocalDate validFrom;

	@Column(name = "valid_until")
	private LocalDate validUntil;

	public boolean effectiveOn(LocalDate day) {
		return archivedAt == null && (validFrom == null || !day.isBefore(validFrom))
			&& (validUntil == null || !day.isAfter(validUntil));
	}

	public void configurePeriod(LocalDate from, LocalDate until) {
		if (from != null && until != null && until.isBefore(from)) throw new IllegalArgumentException("Invalid role period");
		validFrom = from;
		validUntil = until;
	}

	public void changeScope(ScopeType scope) {
		if (templateKey != null && scope != scopeType) throw new IllegalArgumentException("Template scope cannot change");
		scopeType = Objects.requireNonNull(scope);
	}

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

	public static ClubRole custom(UUID clubId, String name, int level, ScopeType scope, String color, UUID createdBy) {
		ClubRole role = new ClubRole();
		role.clubId = Objects.requireNonNull(clubId);
		role.name = Objects.requireNonNull(name);
		role.level = level;
		role.scopeType = Objects.requireNonNull(scope);
		role.color = Objects.requireNonNull(color);
		role.createdBy = Objects.requireNonNull(createdBy);
		return role;
	}

	public static ClubRole restored(UUID clubId, PositionRole key, int level, ScopeType scope, String color, UUID actorId) {
		var role = template(clubId, key, level, scope, color);
		role.createdBy = Objects.requireNonNull(actorId);
		return role;
	}

	public void change(String name, String color, int level) {
		if (archivedAt != null || name == null || name.isBlank() || color == null || level < 1 || level > 9) {
			throw new IllegalArgumentException("Invalid role change");
		}
		this.name = name.trim();
		this.color = color;
		this.level = level;
		this.configurationRevision++;
	}

	public void archive(Instant archivedAt) {
		if (this.archivedAt != null) {
			throw new IllegalStateException("Role is already archived");
		}
		this.archivedAt = Objects.requireNonNull(archivedAt);
	}

}
