package com.clubee.server.modules.event.entity;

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
@Table(name = "event_schedule_change")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventScheduleChange extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "old_start_at", nullable = false, updatable = false)
	private Instant oldStartAt;

	@Column(name = "old_end_at", nullable = false, updatable = false)
	private Instant oldEndAt;

	@Column(name = "new_start_at", nullable = false, updatable = false)
	private Instant newStartAt;

	@Column(name = "new_end_at", nullable = false, updatable = false)
	private Instant newEndAt;

	@Column(name = "reason", nullable = false, length = 500, updatable = false)
	private String reason;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Column(name = "actor_name", nullable = false, length = 150, updatable = false)
	private String actorName;

	@Column(name = "changed_at", nullable = false, updatable = false)
	private Instant changedAt;

	@Column(name = "reconfirm_deadline", updatable = false)
	private Instant reconfirmDeadline;

	public static EventScheduleChange record(
			UUID eventId,
			Instant oldStartAt,
			Instant oldEndAt,
			Instant newStartAt,
			Instant newEndAt,
			String reason,
			UUID actorId,
			String actorName,
			Instant changedAt,
			Instant reconfirmDeadline) {
		EventScheduleChange change = new EventScheduleChange();
		change.eventId = eventId;
		change.oldStartAt = oldStartAt;
		change.oldEndAt = oldEndAt;
		change.newStartAt = newStartAt;
		change.newEndAt = newEndAt;
		change.reason = reason;
		change.actorId = actorId;
		change.actorName = actorName;
		change.changedAt = changedAt;
		change.reconfirmDeadline = reconfirmDeadline;
		return change;
	}

}
