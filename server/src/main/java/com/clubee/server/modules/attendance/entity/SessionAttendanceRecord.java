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
@Table(name = "session_attendance_record")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SessionAttendanceRecord extends BaseEntity {

	@Column(name = "session_id", nullable = false, updatable = false)
	private UUID sessionId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private AttendanceStatus status;

	@Enumerated(EnumType.STRING)
	@Column(name = "method", nullable = false, length = 20)
	private AttendanceMethod method;

	@Column(name = "recorded_at", nullable = false)
	private Instant recordedAt;

	@Column(name = "recorded_by", nullable = false)
	private UUID recordedBy;

	@Column(name = "extra", nullable = false)
	private boolean extra;

	public static SessionAttendanceRecord record(
			UUID sessionId,
			UUID clubId,
			UUID accountId,
			AttendanceStatus status,
			AttendanceMethod method,
			Instant recordedAt,
			UUID recordedBy,
			boolean extra) {
		SessionAttendanceRecord entry = new SessionAttendanceRecord();
		entry.sessionId = sessionId;
		entry.clubId = clubId;
		entry.accountId = accountId;
		entry.status = status;
		entry.method = method;
		entry.recordedAt = recordedAt;
		entry.recordedBy = recordedBy;
		entry.extra = extra;
		return entry;
	}

	public void updateStatus(AttendanceStatus status, AttendanceMethod method, Instant recordedAt, UUID recordedBy) {
		this.status = status;
		this.method = method;
		this.recordedAt = recordedAt;
		this.recordedBy = recordedBy;
	}

}
