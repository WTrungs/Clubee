package com.clubee.server.modules.attendance.entity;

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
@Table(name = "absence_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AbsenceRequest extends BaseEntity {

	@Column(name = "session_id", nullable = false, updatable = false)
	private UUID sessionId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "reason", nullable = false, updatable = false, length = 500)
	private String reason;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private AbsenceRequestStatus status;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "decision_note", length = 500)
	private String decisionNote;

	public static AbsenceRequest submit(UUID sessionId, UUID clubId, UUID accountId, String reason) {
		AbsenceRequest request = new AbsenceRequest();
		request.sessionId = sessionId;
		request.clubId = clubId;
		request.accountId = accountId;
		request.reason = reason;
		request.status = AbsenceRequestStatus.PENDING;
		return request;
	}

	public void withdraw() {
		this.status = AbsenceRequestStatus.WITHDRAWN;
	}

	public void approve(UUID actorId, Instant at, String note) {
		this.status = AbsenceRequestStatus.APPROVED;
		this.decidedBy = actorId;
		this.decidedAt = at;
		this.decisionNote = note;
	}

	public void reject(UUID actorId, Instant at, String note) {
		this.status = AbsenceRequestStatus.REJECTED;
		this.decidedBy = actorId;
		this.decidedAt = at;
		this.decisionNote = note;
	}

}
