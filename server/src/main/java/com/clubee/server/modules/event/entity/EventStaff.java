package com.clubee.server.modules.event.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "event_staff")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventStaff extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "subcommittee_id", nullable = false, updatable = false)
	private UUID subcommitteeId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, length = 20, updatable = false)
	private EventStaffKind kind;

	@Column(name = "source_club_id", updatable = false)
	private UUID sourceClubId;

	@Column(name = "over_quota", nullable = false, updatable = false)
	private boolean overQuota;

	@Column(name = "joined_at", nullable = false, updatable = false)
	private Instant joinedAt;

	@Column(name = "left_at")
	private Instant leftAt;

	public static EventStaff join(
			UUID eventId,
			UUID subcommitteeId,
			UUID accountId,
			EventStaffKind kind,
			boolean overQuota,
			Instant joinedAt) {
		EventStaff staff = new EventStaff();
		if (kind == EventStaffKind.CO_HOST) {
			throw new IllegalArgumentException("Co-host staff require an invitation");
		}
		staff.eventId = eventId;
		staff.subcommitteeId = subcommitteeId;
		staff.accountId = accountId;
		staff.kind = kind;
		staff.overQuota = overQuota;
		staff.joinedAt = joinedAt;
		return staff;
	}

	public static EventStaff joinCoHost(
			UUID eventId,
			UUID subcommitteeId,
			UUID accountId,
			UUID sourceClubId,
			boolean overQuota,
			Instant joinedAt) {
		EventStaff staff = join(eventId, subcommitteeId, accountId, EventStaffKind.MEMBER, overQuota, joinedAt);
		staff.kind = EventStaffKind.CO_HOST;
		staff.sourceClubId = java.util.Objects.requireNonNull(sourceClubId);
		return staff;
	}

	public boolean isActive() {
		return leftAt == null;
	}

	public void leave(Instant at) {
		this.leftAt = at;
	}

}
