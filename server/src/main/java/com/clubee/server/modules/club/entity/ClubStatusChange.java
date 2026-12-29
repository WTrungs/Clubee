package com.clubee.server.modules.club.entity;

import com.clubee.server.common.entity.BaseEntity;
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
@Table(name = "club_status_change")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClubStatusChange extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", nullable = false, updatable = false, length = 20)
	private ClubStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", nullable = false, updatable = false, length = 20)
	private ClubStatus toStatus;

	@Column(nullable = false, updatable = false, length = 500)
	private String reason;

	@Column(name = "changed_by", nullable = false, updatable = false)
	private UUID changedBy;

	public static ClubStatusChange record(UUID clubId, ClubStatus fromStatus, ClubStatus toStatus, String reason,
		UUID changedBy) {
		ClubStatusChange change = new ClubStatusChange();
		change.clubId = clubId;
		change.fromStatus = fromStatus;
		change.toStatus = toStatus;
		change.reason = reason;
		change.changedBy = changedBy;
		return change;
	}

}
