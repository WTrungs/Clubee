package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.SentNotices;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AttendanceEditsTest {

	private static final Instant START = Instant.parse("2026-11-12T11:00:00Z");

	private final UUID clubId = UUID.randomUUID();

	private final UUID activityId = UUID.randomUUID();

	private final UUID recordId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final UUID actorId = UUID.randomUUID();

	private final SentNotices sent = new SentNotices();

	@Mock
	private AuditTrail auditTrail;

	@Mock
	private SessionGuard guard;

	private AttendanceEdits edits;

	@BeforeEach
	void setUp() {
		edits = new AttendanceEdits(auditTrail, sent, guard);
		when(guard.fullNameOf(memberId)).thenReturn("Trần Lan");
	}

	@Test
	void sessionEditIsLoggedWithBothStatusesAndTold() {
		Session session = Session.create(clubId, SessionScopeType.CLUB, null, null, "Tập đàn", "", START,
			START.plusSeconds(3600), "Phòng A", null, null, actorId);
		ReflectionTestUtils.setField(session, "id", activityId);

		edits.edited(session, memberId, new AttendanceEdits.Edit(recordId, AttendanceStatus.ABSENT,
			AttendanceStatus.LATE, "Đến muộn 20 phút", actorId));

		assertThat(logged()).isEqualTo(new AuditRecord(clubId, actorId, "ATTENDANCE_EDIT", AuditObjectType.ATTENDANCE,
			recordId.toString(), "Điểm danh Tập đàn: Trần Lan", Map.of("status", "ABSENT"),
			Map.of("status", "LATE"), "Đến muộn 20 phút"));
		assertThat(sent.only().recipients()).containsExactly(memberId);
		assertThat(sent.only().title()).isEqualTo("Điểm danh của bạn được sửa: Tập đàn");
		assertThat(sent.only().body()).isEqualTo("Vắng không phép → Đi muộn. Lý do: Đến muộn 20 phút");
		assertThat(sent.only().notice().category()).isEqualTo(NotificationCategory.SESSION);
		assertThat(sent.only().notice().target()).isEqualTo(NotificationTarget.session(clubId, activityId));
	}

	@Test
	void eventEditNamesTheDayAndHasNoBeforeForANewRow() {
		EventAttendanceInfo event = new EventAttendanceInfo(activityId, clubId, "CLB Guitar", "Đêm nhạc", START,
			START.plusSeconds(3600), "Hội trường B", "ENDED", false, false, true, actorId);

		edits.edited(event, LocalDate.of(2026, 11, 12), memberId, new AttendanceEdits.Edit(recordId, null,
			AttendanceStatus.PRESENT, "Quên quét mã", actorId));

		AuditRecord logged = logged();
		assertThat(logged.objectLabel()).isEqualTo("Điểm danh Đêm nhạc ngày 2026-11-12: Trần Lan");
		assertThat(logged.before()).isNull();
		assertThat(logged.after()).isEqualTo(Map.of("status", "PRESENT"));
		assertThat(sent.only().body()).isEqualTo("Có mặt. Lý do: Quên quét mã");
		assertThat(sent.only().notice().category()).isEqualTo(NotificationCategory.EVENT);
		assertThat(sent.only().notice().target()).isEqualTo(NotificationTarget.event(clubId, activityId));
	}

	private AuditRecord logged() {
		ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.captor();
		verify(auditTrail).record(captor.capture());
		return captor.getValue();
	}

}
