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
@Table(name = "event_registration")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventRegistration extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", updatable = false)
	private UUID accountId;

	@Column(name = "guest_full_name", length = 100, updatable = false)
	private String guestFullName;

	@Column(name = "guest_email", length = 254, updatable = false)
	private String guestEmail;

	@Column(name = "guest_phone", length = 20, updatable = false)
	private String guestPhone;

	@Column(name = "guest_code", length = 40, updatable = false)
	private String guestCode;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 25)
	private EventRegistrationStatus status;

	@Column(name = "registered_at", nullable = false, updatable = false)
	private Instant registeredAt;

	@Column(name = "promoted_at")
	private Instant promotedAt;

	@Column(name = "reconfirm_deadline")
	private Instant reconfirmDeadline;

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "cancel_kind", length = 20)
	private CancelKind cancelKind;

	public static EventRegistration forMember(
			UUID eventId, UUID clubId, UUID accountId, EventRegistrationStatus status, Instant registeredAt) {
		EventRegistration reg = new EventRegistration();
		reg.eventId = eventId;
		reg.clubId = clubId;
		reg.accountId = accountId;
		reg.status = status;
		reg.registeredAt = registeredAt;
		return reg;
	}

	public static EventRegistration forGuest(
			UUID eventId,
			UUID clubId,
			String fullName,
			String email,
			String phone,
			String code,
			EventRegistrationStatus status,
			Instant registeredAt) {
		EventRegistration reg = new EventRegistration();
		reg.eventId = eventId;
		reg.clubId = clubId;
		reg.guestFullName = fullName;
		reg.guestEmail = email;
		reg.guestPhone = phone;
		reg.guestCode = code;
		reg.status = status;
		reg.registeredAt = registeredAt;
		return reg;
	}

	public void requireReconfirmation(Instant deadline) {
		this.status = EventRegistrationStatus.RECONFIRM_PENDING;
		this.reconfirmDeadline = deadline;
	}

	public void reconfirm() {
		this.status = EventRegistrationStatus.CONFIRMED;
		this.reconfirmDeadline = null;
	}

	public void promote(Instant at) {
		this.status = EventRegistrationStatus.CONFIRMED;
		this.promotedAt = at;
	}

	public void cancel(CancelKind kind, Instant at) {
		this.status = EventRegistrationStatus.CANCELLED;
		this.cancelKind = kind;
		this.cancelledAt = at;
	}

	public boolean isGuest() {
		return accountId == null;
	}

}
