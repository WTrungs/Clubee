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
@Table(name = "club_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Event extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "club_name", nullable = false, length = 150)
	private String clubName;

	@Column(name = "name", nullable = false, length = 150)
	private String name;

	@Column(name = "description", nullable = false, length = 5000)
	private String description;

	@Column(name = "cover_file_id")
	private UUID coverFileId;

	@Column(name = "start_at", nullable = false)
	private Instant startAt;

	@Column(name = "end_at", nullable = false)
	private Instant endAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "format", nullable = false, length = 20)
	private EventFormat format;

	@Column(name = "location", nullable = false, length = 200)
	private String location;

	@Column(name = "online_url", length = 500)
	private String onlineUrl;

	@Column(name = "capacity")
	private Integer capacity;

	@Column(name = "registration_deadline")
	private Instant registrationDeadline;

	@Column(name = "open_to_guests", nullable = false)
	private boolean openToGuests;

	@Column(name = "public_activity", nullable = false)
	private boolean publicActivity;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 30)
	private EventStatus status;

	@Column(name = "proposer_id", nullable = false, updatable = false)
	private UUID proposerId;

	@Column(name = "approver_id")
	private UUID approverId;

	@Column(name = "lead_account_id")
	private UUID leadAccountId;

	@Column(name = "staff_signup_open", nullable = false)
	private boolean staffSignupOpen;

	@Column(name = "rejection_reason", length = 500)
	private String rejectionReason;

	@Column(name = "cancellation_reason", length = 500)
	private String cancellationReason;

	@Enumerated(EnumType.STRING)
	@Column(name = "status_before_cancel", length = 30)
	private EventStatus statusBeforeCancel;

	@Column(name = "search_text", nullable = false)
	private String searchText;

	public static Event create(
			UUID clubId,
			String clubName,
			String name,
			String description,
			Instant startAt,
			Instant endAt,
			EventFormat format,
			String location,
			String onlineUrl,
			Integer capacity,
			Instant registrationDeadline,
			boolean openToGuests,
			boolean publicActivity,
			EventStatus initialStatus,
			UUID proposerId,
			UUID approverId,
			UUID leadAccountId) {
		Event event = new Event();
		event.clubId = clubId;
		event.clubName = clubName;
		event.name = name;
		event.description = description;
		event.startAt = startAt;
		event.endAt = endAt;
		event.format = format;
		event.location = location;
		event.onlineUrl = onlineUrl;
		event.capacity = capacity;
		event.registrationDeadline = registrationDeadline;
		event.openToGuests = openToGuests;
		event.publicActivity = publicActivity;
		event.status = initialStatus;
		event.proposerId = proposerId;
		event.approverId = approverId;
		event.leadAccountId = leadAccountId;
		event.staffSignupOpen = false;
		event.refreshSearchText();
		return event;
	}

	public void submit() {
		this.status = EventStatus.PENDING_APPROVAL;
		this.rejectionReason = null;
	}

	public void approve(UUID approverId, UUID leadAccountId) {
		this.status = EventStatus.APPROVED;
		this.approverId = approverId;
		this.leadAccountId = leadAccountId;
		this.rejectionReason = null;
	}

	public void transferLead(UUID accountId) {
		this.leadAccountId = java.util.Objects.requireNonNull(accountId);
	}

	public void clearLead() {
		this.leadAccountId = null;
	}

	public void reject(UUID approverId, String reason) {
		this.status = EventStatus.DRAFT;
		this.approverId = approverId;
		this.rejectionReason = reason;
	}

	public void openRegistration() {
		this.status = EventStatus.REGISTRATION_OPEN;
	}

	public void reschedule(Instant newStartAt, Instant newEndAt, Instant newDeadline) {
		this.startAt = newStartAt;
		this.endAt = newEndAt;
		if (newDeadline != null) {
			this.registrationDeadline = newDeadline;
		}
		else if (this.registrationDeadline != null && !this.registrationDeadline.isBefore(newStartAt)) {
			this.registrationDeadline = null;
		}
	}

	public void cancel(String reason) {
		this.statusBeforeCancel = this.status;
		this.status = EventStatus.CANCELLED;
		this.cancellationReason = reason;
		this.staffSignupOpen = false;
	}

	public void close() {
		this.status = EventStatus.CLOSED;
		this.staffSignupOpen = false;
	}

	public void setStaffSignupOpen(boolean open) {
		this.staffSignupOpen = open;
	}

	public void changeCover(UUID coverFileId) {
		this.coverFileId = coverFileId;
	}

	public EventStatus effectiveStatus(Instant now) {
		if (status == EventStatus.REGISTRATION_OPEN || status == EventStatus.APPROVED) {
			if (!now.isBefore(endAt)) {
				return EventStatus.ENDED;
			}
			if (!now.isBefore(startAt)) {
				return EventStatus.ONGOING;
			}
		}
		else if (status == EventStatus.ONGOING && !now.isBefore(endAt)) {
			return EventStatus.ENDED;
		}
		return status;
	}

	public boolean isRegistrationOpen(Instant now) {
		EventStatus effective = effectiveStatus(now);
		return effective == EventStatus.REGISTRATION_OPEN
			&& (registrationDeadline == null || now.isBefore(registrationDeadline));
	}

	private void refreshSearchText() {
		this.searchText = EventSearchText.normalize(name + " " + location);
	}

}
