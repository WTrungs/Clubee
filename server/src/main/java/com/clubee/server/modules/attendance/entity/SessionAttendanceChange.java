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
@Table(name = "session_attendance_change")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SessionAttendanceChange extends BaseEntity {

	@Column(name = "record_id", nullable = false, updatable = false)
	private UUID recordId;

	@Column(name = "changed_by", nullable = false, updatable = false)
	private UUID changedBy;

	@Column(name = "changed_at", nullable = false, updatable = false)
	private Instant changedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", length = 20, updatable = false)
	private AttendanceStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", nullable = false, length = 20, updatable = false)
	private AttendanceStatus toStatus;

	@Column(name = "reason", nullable = false, length = 500, updatable = false)
	private String reason;

	public static SessionAttendanceChange of(
			UUID recordId,
			UUID changedBy,
			Instant changedAt,
			AttendanceStatus fromStatus,
			AttendanceStatus toStatus,
			String reason) {
		SessionAttendanceChange change = new SessionAttendanceChange();
		change.recordId = recordId;
		change.changedBy = changedBy;
		change.changedAt = changedAt;
		change.fromStatus = fromStatus;
		change.toStatus = toStatus;
		change.reason = reason;
		return change;
	}

}
