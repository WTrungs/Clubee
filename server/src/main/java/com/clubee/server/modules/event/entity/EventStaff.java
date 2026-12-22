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

	@Column(name = "co_host_id", updatable = false)
	private UUID coHostId;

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

	public static EventStaff coHost(UUID eventId, UUID subcommitteeId, UUID accountId,
			EventCoHost invitation, boolean overQuota, Instant joinedAt) {
		if (!eventId.equals(invitation.getEventId()) || invitation.getStatus() != CoHostStatus.ACCEPTED) {
			throw new IllegalArgumentException("Co-host invitation is not active for this event");
		}
		var result = join(eventId, subcommitteeId, accountId, EventStaffKind.MEMBER, overQuota, joinedAt);
		result.kind = EventStaffKind.CO_HOST;
		result.coHostId = java.util.Objects.requireNonNull(invitation.getId());
		return result;
	}

	public void leave(Instant now) {
		if (leftAt != null) {
			throw new IllegalStateException("Staff member has already left");
		}
		leftAt = java.util.Objects.requireNonNull(now);
	}

	public boolean isActive() {
		return leftAt == null;
	}

}
