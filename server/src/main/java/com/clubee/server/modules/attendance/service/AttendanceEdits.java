package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AttendanceEdits {

	static final String ACTION = "ATTENDANCE_EDIT";

	private final AuditTrail auditTrail;

	private final Notifier notifier;

	private final SessionGuard guard;

	void edited(Session session, UUID accountId, Edit edit) {
		log(session.getClubId(), session.getTitle(), accountId, edit);
		tell(accountId, session.getTitle(), edit, session.getClubId(), NotificationCategory.SESSION,
			NotificationTarget.session(session.getClubId(), session.getId()));
	}

	void edited(EventAttendanceInfo event, LocalDate day, UUID accountId, Edit edit) {
		log(event.clubId(), event.name() + " ngày " + day, accountId, edit);
		tell(accountId, event.name(), edit, event.clubId(), NotificationCategory.EVENT,
			NotificationTarget.event(event.clubId(), event.id()));
	}

	private void log(UUID clubId, String activity, UUID accountId, Edit edit) {
		auditTrail.record(new AuditRecord(clubId, edit.actorId(), ACTION, AuditObjectType.ATTENDANCE,
			edit.recordId().toString(), "Điểm danh " + activity + ": " + guard.fullNameOf(accountId),
			edit.from() == null ? null : Map.of("status", edit.from().name()),
			Map.of("status", edit.to().name()), edit.reason()));
	}

	private void tell(UUID accountId, String activity, Edit edit, UUID clubId, NotificationCategory category,
		NotificationTarget target) {
		String change = edit.from() == null ? "" : AttendanceStatusText.of(edit.from()) + " → ";
		notifier.notify(List.of(accountId), new Notice(clubId, category,
			"Điểm danh của bạn được sửa: " + activity,
			change + AttendanceStatusText.of(edit.to()) + ". Lý do: " + edit.reason(), target, edit.actorId()));
	}

	record Edit(UUID recordId, AttendanceStatus from, AttendanceStatus to, String reason, UUID actorId) {
	}

}
