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
@Table(name = "event_staff_signup_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StaffSignupRequest extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "subcommittee_id", nullable = false, updatable = false)
	private UUID subcommitteeId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "note", nullable = false, length = 500, updatable = false)
	private String note;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private StaffSignupStatus status;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "reason", length = 500)
	private String reason;

	public static StaffSignupRequest create(UUID eventId, UUID subcommitteeId, UUID accountId, String note) {
		StaffSignupRequest req = new StaffSignupRequest();
		req.eventId = eventId;
		req.subcommitteeId = subcommitteeId;
		req.accountId = accountId;
		req.note = note;
		req.status = StaffSignupStatus.PENDING;
		return req;
	}

	public void approve(UUID actorId, Instant at) {
		this.status = StaffSignupStatus.APPROVED;
		this.decidedBy = actorId;
		this.decidedAt = at;
	}

	public void reject(UUID actorId, Instant at, String reason) {
		this.status = StaffSignupStatus.REJECTED;
		this.decidedBy = actorId;
		this.decidedAt = at;
		this.reason = reason;
	}

}
