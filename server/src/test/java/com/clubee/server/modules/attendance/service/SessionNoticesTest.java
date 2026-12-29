package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.RecurrenceFrequency;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.SentNotices;
import com.clubee.server.modules.notification.api.SentNotices.Sent;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionNoticesTest {

	private static final Instant START = Instant.parse("2026-11-12T11:00:00Z");

	private final UUID clubId = UUID.randomUUID();

	private final UUID creatorId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final UUID boardId = UUID.randomUUID();

	private final SentNotices sent = new SentNotices();

	private final Session session = session(START);

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	private SessionNotices notices;

	@BeforeEach
	void setUp() {
		notices = new SessionNotices(sent,
			new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class)));
		lenient().when(membershipQuery.findWorkingByClub(clubId))
			.thenReturn(List.of(member(creatorId), member(memberId)));
		lenient().when(accountDirectory.namesOf(Set.of(memberId)))
			.thenReturn(Map.of(memberId, new PersonName(memberId, "Trần Lan")));
	}

	@Test
	void newSessionReachesWorkingMembersExceptItsCreator() {
		notices.created(session, creatorId);

		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactly(memberId);
		assertThat(notice.title()).isEqualTo("Buổi sinh hoạt mới: Tập đàn");
		assertThat(notice.body()).isEqualTo("18:00 – 20:00, 12/11/2026 tại Phòng A.");
		assertThat(notice.notice().category()).isEqualTo(NotificationCategory.SESSION);
		assertThat(notice.notice().target()).isEqualTo(NotificationTarget.session(clubId, session.getId()));
	}

	@Test
	void seriesSendsOneNoticeThatOpensItsFirstSession() {
		List<Session> sessions = List.of(session, session(START.plus(Duration.ofDays(7))),
			session(START.plus(Duration.ofDays(14))));

		notices.seriesCreated(sessions, RecurrenceFrequency.WEEKLY, creatorId);
		notices.seriesCreated(sessions, RecurrenceFrequency.MONTHLY, creatorId);

		assertThat(sent.all()).extracting(Sent::title).containsOnly("Chuỗi buổi sinh hoạt mới: Tập đàn");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"3 buổi hằng tuần từ 12/11/2026 đến 26/11/2026, bắt đầu lúc 18:00 tại Phòng A.",
			"3 buổi hằng tháng từ 12/11/2026 đến 26/11/2026, bắt đầu lúc 18:00 tại Phòng A.");
		assertThat(sent.all().getFirst().notice().target())
			.isEqualTo(NotificationTarget.session(clubId, session.getId()));
	}

	@Test
	void movedAndCancelledSessionsSayWhatChanged() {
		notices.moved(session, creatorId);
		session.cancel(creatorId, START, "Phòng hỏng điện");
		notices.cancelled(session, creatorId);

		assertThat(sent.titlesFor(memberId)).containsExactly(
			"Buổi sinh hoạt đổi giờ hoặc địa điểm: Tập đàn", "Buổi sinh hoạt bị hủy: Tập đàn");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"Lịch mới: 18:00 – 20:00, 12/11/2026 tại Phòng A.",
			"18:00 – 20:00, 12/11/2026. Lý do: Phòng hỏng điện");
	}

	@Test
	void promotedMemberIsTold() {
		notices.promoted(session, memberId, creatorId);

		assertThat(sent.only().recipients()).containsExactly(memberId);
		assertThat(sent.only().title()).isEqualTo("Bạn đã được nhận chỗ: Tập đàn");
		assertThat(sent.only().body()).isEqualTo("Một chỗ vừa trống nên bạn được đôn từ danh sách chờ.");
	}

	@Test
	void absenceRequestGoesToTheCreatorWhileTheyStillRunTheSession() {
		when(membershipQuery.findCurrent(clubId, creatorId)).thenReturn(Optional.of(member(creatorId)));

		notices.absenceRequested(session, request());

		assertThat(sent.only().recipients()).containsExactly(creatorId);
		assertThat(sent.only().title()).isEqualTo("Đơn xin phép vắng: Tập đàn");
		assertThat(sent.only().body()).isEqualTo("Trần Lan: Bận thi cuối kỳ");
	}

	@Test
	void absenceRequestGoesToOtherManagersOnceTheCreatorIsGone() {
		when(membershipQuery.findCurrent(clubId, creatorId)).thenReturn(Optional.empty());
		when(clubAccess.holdersOf(clubId, Permission.ATT_03, AccessScope.club())).thenReturn(Set.of(boardId, memberId));

		notices.absenceRequested(session, request());

		assertThat(sent.only().recipients()).containsExactly(boardId);
	}

	@Test
	void absenceDecisionGoesBackToTheRequester() {
		AbsenceRequest approved = request();
		approved.approve(boardId, START, null);
		AbsenceRequest rejected = request();
		rejected.reject(boardId, START, "Buổi này bắt buộc");

		notices.absenceDecided(session, approved);
		notices.absenceDecided(session, rejected);

		assertThat(sent.titlesFor(memberId)).containsExactly(
			"Đơn xin phép đã được duyệt: Tập đàn", "Đơn xin phép bị từ chối: Tập đàn");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"Bạn được ghi Vắng có phép ở buổi 18:00 – 20:00, 12/11/2026.", "Lý do: Buổi này bắt buộc");
	}

	private AbsenceRequest request() {
		return AbsenceRequest.submit(session.getId(), clubId, memberId, "Bận thi cuối kỳ");
	}

	private MembershipView member(UUID accountId) {
		return new MembershipView(UUID.randomUUID(), clubId, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1));
	}

	private Session session(Instant startAt) {
		Session created = Session.create(clubId, SessionScopeType.CLUB, null, null, "Tập đàn", "", startAt,
			startAt.plus(Duration.ofHours(2)), "Phòng A", null, null, creatorId);
		ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
		return created;
	}

}
