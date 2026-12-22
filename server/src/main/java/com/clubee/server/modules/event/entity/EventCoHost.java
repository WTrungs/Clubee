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
@Table(name = "event_co_host")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventCoHost extends BaseEntity {
	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;
	@Column(name = "host_club_id", nullable = false, updatable = false)
	private UUID hostClubId;
	@Column(name = "guest_club_id", nullable = false, updatable = false)
	private UUID guestClubId;
	@Column(name = "guest_club_name", nullable = false, updatable = false, length = 150)
	private String guestClubName;
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private CoHostStatus status;
	@Column(nullable = false, updatable = false, length = 500)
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
	@Column(name = "removed_at")
	private Instant removedAt;
	@Column(name = "remove_reason", length = 500)
	private String removeReason;

	public static EventCoHost invite(UUID eventId, UUID host, UUID guest, String guestName,
			UUID actorId, String message, Instant now) {
		if (eventId == null || host == null || guest == null || host.equals(guest) || actorId == null
				|| guestName == null || message == null || message.length() > 500 || now == null) {
			throw new IllegalArgumentException("Invalid co-host invitation");
		}
		var result = new EventCoHost();
		result.eventId = eventId;
		result.hostClubId = host;
		result.guestClubId = guest;
		result.guestClubName = guestName;
		result.invitedBy = actorId;
		result.message = message;
		result.invitedAt = now;
		result.status = CoHostStatus.SENT;
		return result;
	}

	public void decide(boolean accept, UUID actorId, String note, Instant now) {
		if (status != CoHostStatus.SENT || actorId == null || now == null
				|| (note != null && note.length() > 500) || (!accept && (note == null || note.length() < 5))) {
			throw new IllegalArgumentException("Invalid co-host decision");
		}
		status = accept ? CoHostStatus.ACCEPTED : CoHostStatus.DECLINED;
		decidedBy = actorId;
		decidedAt = now;
		decisionNote = note;
	}

	public void remove(String reason, Instant now) {
		if (status != CoHostStatus.ACCEPTED || reason == null || reason.length() < 5
				|| reason.length() > 500 || now == null) {
			throw new IllegalArgumentException("Invalid co-host removal");
		}
		status = CoHostStatus.REMOVED;
		removedAt = now;
		removeReason = reason;
	}
}
