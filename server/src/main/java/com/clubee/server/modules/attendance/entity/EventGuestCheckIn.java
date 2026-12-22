package com.clubee.server.modules.attendance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "event_guest_checkin")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventGuestCheckIn extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "day_date", nullable = false, updatable = false)
	private LocalDate dayDate;

	@Column(name = "registration_id", nullable = false, updatable = false)
	private UUID registrationId;

	@Column(name = "checked_in_by", nullable = false, updatable = false)
	private UUID checkedInBy;

	@Column(name = "checked_in_at", nullable = false, updatable = false)
	private Instant checkedInAt;

	public static EventGuestCheckIn of(
			UUID eventId, UUID clubId, LocalDate dayDate, UUID registrationId, UUID checkedInBy, Instant at) {
		EventGuestCheckIn rec = new EventGuestCheckIn();
		rec.eventId = eventId;
		rec.clubId = clubId;
		rec.dayDate = dayDate;
		rec.registrationId = registrationId;
		rec.checkedInBy = checkedInBy;
		rec.checkedInAt = at;
		return rec;
	}

}
