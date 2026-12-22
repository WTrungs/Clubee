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
@Table(name = "event_cohost")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventCoHost extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "host_club_id", nullable = false, updatable = false)
	private UUID hostClubId;

	@Column(name = "cohost_club_id", nullable = false, updatable = false)
	private UUID coHostClubId;

	@Column(name = "cohost_club_name", nullable = false, length = 150)
	private String coHostClubName;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private EventCoHostStatus status;

	@Column(name = "message", nullable = false, length = 500)
	private String message;

	@Column(name = "invited_by", nullable = false, updatable = false)
	private UUID invitedBy;

	@Column(name = "invited_at", nullable = false, updatable = false)
	private Instant invitedAt;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "decision_note", length = 500)
	private String decisionNote;

	@Column(name = "removed_by")
	private UUID removedBy;

	@Column(name = "removed_at")
	private Instant removedAt;

	@Column(name = "remove_reason", length = 500)
	private String removeReason;

	public static EventCoHost invite(
			UUID eventId,
			UUID hostClubId,
			UUID coHostClubId,
			String coHostClubName,
			String message,
			UUID invitedBy,
			Instant invitedAt) {
		EventCoHost ch = new EventCoHost();
		ch.eventId = eventId;
		ch.hostClubId = hostClubId;
		ch.coHostClubId = coHostClubId;
		ch.coHostClubName = coHostClubName;
		ch.status = EventCoHostStatus.SENT;
		ch.message = message == null ? "" : message;
		ch.invitedBy = invitedBy;
		ch.invitedAt = invitedAt;
		return ch;
	}

	public void accept(UUID actorId, String note, Instant at) {
		this.status = EventCoHostStatus.ACCEPTED;
		this.decidedBy = actorId;
		this.decidedAt = at;
		this.decisionNote = note == null || note.isBlank() ? null : note;
	}

	public void decline(UUID actorId, String note, Instant at) {
		this.status = EventCoHostStatus.DECLINED;
		this.decidedBy = actorId;
		this.decidedAt = at;
		this.decisionNote = note;
	}

	public void remove(UUID actorId, String reason, Instant at) {
		this.status = EventCoHostStatus.REMOVED;
		this.removedBy = actorId;
		this.removedAt = at;
		this.removeReason = reason;
	}

}
