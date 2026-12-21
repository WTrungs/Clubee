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
@Table(name = "club_session")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Session extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Enumerated(EnumType.STRING)
	@Column(name = "scope_type", nullable = false, updatable = false, length = 20)
	private SessionScopeType scopeType;

	@Column(name = "department_id", updatable = false)
	private UUID departmentId;

	@Column(name = "series_id", updatable = false)
	private UUID seriesId;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "description", nullable = false, length = 3000)
	private String description;

	@Column(name = "start_at", nullable = false)
	private Instant startAt;

	@Column(name = "end_at", nullable = false)
	private Instant endAt;

	@Column(name = "location", nullable = false, length = 200)
	private String location;

	@Column(name = "capacity")
	private Integer capacity;

	@Column(name = "registration_deadline")
	private Instant registrationDeadline;

	@Column(name = "search_text", nullable = false)
	private String searchText;

	@Column(name = "attendance_closed_at")
	private Instant attendanceClosedAt;

	@Column(name = "attendance_closed_by")
	private UUID attendanceClosedBy;

	@Column(name = "attendance_sheet_version", nullable = false)
	private long attendanceSheetVersion;

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	@Column(name = "cancelled_by")
	private UUID cancelledBy;

	@Column(name = "cancel_reason", length = 500)
	private String cancelReason;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	public static Session create(
			UUID clubId,
			SessionScopeType scopeType,
			UUID departmentId,
			UUID seriesId,
			String title,
			String description,
			Instant startAt,
			Instant endAt,
			String location,
			Integer capacity,
			Instant registrationDeadline,
			UUID createdBy) {
		Session session = new Session();
		session.clubId = clubId;
		session.scopeType = scopeType;
		session.departmentId = departmentId;
		session.seriesId = seriesId;
		session.title = title;
		session.description = description;
		session.startAt = startAt;
		session.endAt = endAt;
		session.location = location;
		session.capacity = capacity;
		session.registrationDeadline = registrationDeadline;
		session.createdBy = createdBy;
		session.refreshSearchText();
		return session;
	}

	public void update(
			String title,
			String description,
			Instant startAt,
			Instant endAt,
			String location,
			Integer capacity,
			Instant registrationDeadline) {
		this.title = title;
		this.description = description;
		this.startAt = startAt;
		this.endAt = endAt;
		this.location = location;
		this.capacity = capacity;
		this.registrationDeadline = registrationDeadline;
		refreshSearchText();
	}

	public void cancel(UUID actorId, Instant at, String reason) {
		this.cancelledAt = at;
		this.cancelledBy = actorId;
		this.cancelReason = reason;
	}

	public void closeAttendance(UUID actorId, Instant at) {
		this.attendanceClosedAt = at;
		this.attendanceClosedBy = actorId;
		this.attendanceSheetVersion++;
	}

	public void bumpAttendanceSheetVersion() {
		this.attendanceSheetVersion++;
	}

	public boolean isCancelled() {
		return cancelledAt != null;
	}

	public boolean isAttendanceClosed() {
		return attendanceClosedAt != null;
	}

	public Instant effectiveRegistrationDeadline() {
		return registrationDeadline != null ? registrationDeadline : startAt;
	}

	private void refreshSearchText() {
		this.searchText = AttendanceSearchText.normalize(title + " " + location);
	}

}
