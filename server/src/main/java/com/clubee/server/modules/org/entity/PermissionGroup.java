package com.clubee.server.modules.org.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "org_permission_group")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PermissionGroup extends BaseEntity {
	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;
	@Column(nullable = false, length = 50)
	private String name;
	@Column(name = "permission_codes", nullable = false, columnDefinition = "TEXT")
	private String permissionCodes;
	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;
	@Column(name = "archived_at")
	private Instant archivedAt;

	public static PermissionGroup create(UUID clubId, String name, String codes, UUID actorId) {
		var result = new PermissionGroup();
		result.clubId = java.util.Objects.requireNonNull(clubId);
		result.createdBy = java.util.Objects.requireNonNull(actorId);
		result.change(name, codes);
		return result;
	}

	public void change(String name, String codes) {
		if (archivedAt != null || name == null || name.trim().length() < 2 || name.trim().length() > 50 || codes == null) {
			throw new IllegalArgumentException("Invalid permission group");
		}
		this.name = name.trim();
		this.permissionCodes = codes;
	}

	public void archive(Instant now) {
		if (archivedAt != null) throw new IllegalStateException("Group already archived");
		archivedAt = java.util.Objects.requireNonNull(now);
	}
}
