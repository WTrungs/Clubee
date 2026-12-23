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
@Table(name = "event_attendance_day")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventAttendanceDay extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "day_date", nullable = false, updatable = false)
	private LocalDate dayDate;

	@Column(name = "closed_at")
	private Instant closedAt;

	@Column(name = "closed_by")
	private UUID closedBy;

	@Column(name = "sheet_version", nullable = false)
	private long sheetVersion;

	public static EventAttendanceDay open(UUID eventId, UUID clubId, LocalDate dayDate) {
		EventAttendanceDay day = new EventAttendanceDay();
		day.eventId = eventId;
		day.clubId = clubId;
		day.dayDate = dayDate;
		return day;
	}

	public boolean isClosed() {
		return closedAt != null;
	}

	public void close(UUID actorId, Instant at) {
		this.closedBy = actorId;
		this.closedAt = at;
		this.sheetVersion += 1;
	}

	public void bumpSheetVersion() {
		this.sheetVersion += 1;
	}

}
