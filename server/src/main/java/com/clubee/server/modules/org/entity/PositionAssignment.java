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
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "position_assignment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PositionAssignment extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private PositionRole role;

	@Enumerated(EnumType.STRING)
	@Column(name = "scope_type", nullable = false, length = 20, updatable = false)
	private ScopeType scopeType;

	@Column(name = "scope_id", nullable = false, updatable = false)
	private UUID scopeId;

	@Column(name = "start_on", nullable = false)
	private LocalDate startOn;

	@Column(name = "end_on")
	private LocalDate endOn;

	@Column(name = "assigned_by", nullable = false, updatable = false)
	private UUID assignedBy;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	@Column(name = "revoke_reason", length = 500)
	private String revokeReason;

	public static PositionAssignment clubPosition(UUID clubId, UUID accountId, PositionRole role, LocalDate startOn,
		LocalDate endOn, UUID assignedBy) {
		PositionAssignment position = new PositionAssignment();
		position.clubId = clubId;
		position.accountId = accountId;
		position.role = role;
		position.scopeType = ScopeType.CLUB;
		position.scopeId = clubId;
		position.startOn = startOn;
		position.endOn = endOn;
		position.assignedBy = assignedBy;
		return position;
	}

	public static PositionAssignment scopedPosition(UUID clubId, UUID accountId, PositionRole role,
		ScopeType scopeType, UUID scopeId, LocalDate startOn, LocalDate endOn, UUID assignedBy) {
		PositionAssignment position = clubPosition(clubId, accountId, role, startOn, endOn, assignedBy);
		position.scopeType = scopeType;
		position.scopeId = scopeId;
		return position;
	}

}
