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
@Table(name = "leave_request")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveRequest extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "membership_id", nullable = false, updatable = false)
	private UUID membershipId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(nullable = false, updatable = false, length = 500)
	private String reason;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private LeaveRequestStatus status;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "decision_note", length = 500)
	private String decisionNote;

	public static LeaveRequest of(UUID clubId, UUID membershipId, UUID accountId, String reason) {
		LeaveRequest request = new LeaveRequest();
		request.clubId = clubId;
		request.membershipId = membershipId;
		request.accountId = accountId;
		request.reason = reason;
		request.status = LeaveRequestStatus.PENDING;
		return request;
	}

	public boolean isPending() {
		return status == LeaveRequestStatus.PENDING;
	}

	public void close(LeaveRequestStatus status, UUID actorId, Instant at, String note) {
		if (!isPending() || status == LeaveRequestStatus.PENDING) {
			throw new IllegalStateException("Leave request is already closed");
		}
		this.status = status;
		this.decidedBy = Objects.requireNonNull(actorId);
		this.decidedAt = Objects.requireNonNull(at);
		this.decisionNote = note;
	}

}
