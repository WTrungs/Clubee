package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AttendancePoints {

	private final ContributionLedger ledger;

	void closed(Session session, Map<UUID, AttendanceStatus> statuses, Instant closedAt) {
		ledger.recordAttendance(refOf(session), null, marksOf(statuses), closedAt);
	}

	void closed(EventAttendanceInfo event, LocalDate day, Map<UUID, AttendanceStatus> statuses, Instant closedAt) {
		ledger.recordAttendance(refOf(event), day, marksOf(statuses), closedAt);
	}

	void edited(Session session, UUID accountId, AttendanceStatus from, AttendanceStatus to, Instant at) {
		ledger.recordAttendanceEdit(refOf(session), null, accountId, markOf(from), markOf(to),
			session.getAttendanceClosedAt(), at);
	}

	void edited(EventAttendanceInfo event, LocalDate day, UUID accountId, AttendanceStatus from, AttendanceStatus to,
		Instant closedAt, Instant at) {
		ledger.recordAttendanceEdit(refOf(event), day, accountId, markOf(from), markOf(to), closedAt, at);
	}

	private static ActivityRef refOf(Session session) {
		return new ActivityRef(session.getClubId(), ContributionRefType.SESSION, session.getId(), session.getTitle());
	}

	private static ActivityRef refOf(EventAttendanceInfo event) {
		return new ActivityRef(event.clubId(), ContributionRefType.EVENT, event.id(), event.name());
	}

	private static Map<UUID, AttendanceMark> marksOf(Map<UUID, AttendanceStatus> statuses) {
		Map<UUID, AttendanceMark> marks = new LinkedHashMap<>();
		statuses.forEach((accountId, status) -> marks.put(accountId, markOf(status)));
		return marks;
	}

	private static AttendanceMark markOf(AttendanceStatus status) {
		return status == null ? null : AttendanceMark.valueOf(status.name());
	}

}
