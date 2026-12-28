package com.clubee.server.modules.roster.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "member_backlog_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BacklogItem extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "membership_id", nullable = false, updatable = false)
	private UUID membershipId;

	@Column(name = "former_member_id", nullable = false, updatable = false)
	private UUID formerMemberId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private BacklogKind kind;

	@Column(name = "ref_id", nullable = false, updatable = false)
	private UUID refId;

	@Enumerated(EnumType.STRING)
	@Column(name = "resolution_action", length = 20)
	private BacklogAction resolutionAction;

	@Column(name = "resolution_person_id")
	private UUID resolutionPersonId;

	@Column(name = "resolution_reason", length = 500)
	private String resolutionReason;

	@Column(name = "resolved_by")
	private UUID resolvedBy;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	public static BacklogItem of(UUID clubId, UUID membershipId, UUID formerMemberId, BacklogKind kind, UUID refId) {
		BacklogItem item = new BacklogItem();
		item.clubId = clubId;
		item.membershipId = membershipId;
		item.formerMemberId = formerMemberId;
		item.kind = kind;
		item.refId = refId;
		return item;
	}

	public boolean isResolved() {
		return resolutionAction != null;
	}

	public void resolve(BacklogAction action, UUID personId, String reason, UUID actorId, Instant at) {
		if (isResolved()) {
			throw new IllegalStateException("Backlog item is already resolved");
		}
		this.resolutionAction = Objects.requireNonNull(action);
		this.resolutionPersonId = personId;
		this.resolutionReason = reason;
		this.resolvedBy = Objects.requireNonNull(actorId);
		this.resolvedAt = Objects.requireNonNull(at);
	}

}
