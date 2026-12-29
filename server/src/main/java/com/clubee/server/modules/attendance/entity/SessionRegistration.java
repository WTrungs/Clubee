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
@Table(name = "session_registration")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SessionRegistration extends BaseEntity {

	@Column(name = "session_id", nullable = false, updatable = false)
	private UUID sessionId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private RegistrationStatus status;

	@Column(name = "registered_at", nullable = false, updatable = false)
	private Instant registeredAt;

	@Column(name = "promoted_at")
	private Instant promotedAt;

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	public static SessionRegistration create(
			UUID sessionId, UUID clubId, UUID accountId, RegistrationStatus status, Instant registeredAt) {
		SessionRegistration reg = new SessionRegistration();
		reg.sessionId = sessionId;
		reg.clubId = clubId;
		reg.accountId = accountId;
		reg.status = status;
		reg.registeredAt = registeredAt;
		return reg;
	}

	public void promote(Instant at) {
		this.status = RegistrationStatus.CONFIRMED;
		this.promotedAt = at;
	}

	public void cancel(Instant at) {
		this.status = RegistrationStatus.CANCELLED;
		this.cancelledAt = at;
	}

}
