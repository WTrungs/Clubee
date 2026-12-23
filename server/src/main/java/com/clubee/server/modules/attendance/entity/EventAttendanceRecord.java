package com.clubee.server.modules.attendance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "event_attendance_record")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventAttendanceRecord extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "day_date", nullable = false, updatable = false)
	private LocalDate dayDate;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private AttendanceStatus status;

	@Enumerated(EnumType.STRING)
	@Column(name = "method", nullable = false, length = 20)
	private AttendanceMethod method;

	@Column(name = "extra", nullable = false)
	private boolean extra;

	@Column(name = "recorded_by")
	private UUID recordedBy;

	@Column(name = "recorded_at", nullable = false)
	private Instant recordedAt;

	public static EventAttendanceRecord record(
			UUID eventId,
			UUID clubId,
			LocalDate dayDate,
			UUID accountId,
			AttendanceStatus status,
			AttendanceMethod method,
			boolean extra,
			UUID recordedBy,
			Instant recordedAt) {
		EventAttendanceRecord rec = new EventAttendanceRecord();
		rec.eventId = eventId;
		rec.clubId = clubId;
		rec.dayDate = dayDate;
		rec.accountId = accountId;
		rec.status = status;
		rec.method = method;
		rec.extra = extra;
		rec.recordedBy = recordedBy;
		rec.recordedAt = recordedAt;
		return rec;
	}

	public void updateManual(AttendanceStatus newStatus, UUID actorId, Instant at) {
		this.status = newStatus;
		this.method = AttendanceMethod.MANUAL;
		this.recordedBy = actorId;
		this.recordedAt = at;
	}

}
