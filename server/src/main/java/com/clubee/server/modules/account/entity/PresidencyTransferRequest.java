package com.clubee.server.modules.account.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "presidency_transfer_request")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PresidencyTransferRequest extends BaseEntity {
	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;
	@Column(name = "requested_by", nullable = false, updatable = false)
	private UUID requestedBy;
	@Column(nullable = false, length = 500, updatable = false)
	private String reason;
	@Column(nullable = false, length = 20)
	private String status;
	@Column(name = "resolved_by")
	private UUID resolvedBy;
	@Column(name = "successor_id")
	private UUID successorId;
	@Column(name = "resolved_at")
	private Instant resolvedAt;

	public static PresidencyTransferRequest pending(UUID clubId, UUID requestedBy, String reason) {
		var request = new PresidencyTransferRequest();
		request.clubId = clubId;
		request.requestedBy = requestedBy;
		request.reason = reason;
		request.status = "PENDING";
		return request;
	}

	public void complete(UUID administratorId, UUID successorId, Instant at) {
		if (!"PENDING".equals(status)) throw new IllegalStateException("Request is not pending");
		this.status = "COMPLETED";
		this.resolvedBy = administratorId;
		this.successorId = successorId;
		this.resolvedAt = at;
	}
}
