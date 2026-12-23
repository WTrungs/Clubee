package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventScheduleChange;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.entity.StaffSignupRequest;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.SentNotices;
import com.clubee.server.modules.notification.api.SentNotices.Sent;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EventNoticesTest {

	private static final Instant OLD_START = Instant.parse("2026-11-20T11:00:00Z");

	private static final Instant START = Instant.parse("2026-11-27T11:00:00Z");

	private static final Instant CONFIRM_BY = Instant.parse("2026-11-12T03:00:00Z");

	private static final String MOVED = "Từ 18:00 – 20:00, 20/11/2026 sang 18:00 – 20:00, 27/11/2026. ";

	private final UUID clubId = UUID.randomUUID();

	private final UUID partnerClubId = UUID.randomUUID();

	private final UUID actorId = UUID.randomUUID();

	private final UUID leadId = UUID.randomUUID();

	private final UUID staffId = UUID.randomUUID();

	private final UUID seatedId = UUID.randomUUID();

	private final UUID waitingId = UUID.randomUUID();

	private final SentNotices sent = new SentNotices();

	private final Event event = event();

	@Mock
	private MailOutbox mailOutbox;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private EventGuard guard;

	@Mock
	private EventStaffRepository staffRepository;

	private EventNotices notices;

	@BeforeEach
	void setUp() {
		notices = new EventNotices(sent, mailOutbox, clubAccess, guard, staffRepository);
		lenient().when(staffRepository.findByEventIdAndLeftAtIsNull(event.getId())).thenReturn(List.of(
			EventStaff.join(event.getId(), UUID.randomUUID(), staffId, EventStaffKind.MEMBER, false, OLD_START),
			EventStaff.join(event.getId(), UUID.randomUUID(), seatedId, EventStaffKind.MEMBER, false, OLD_START)));
		lenient().when(guard.fullNameOf(actorId)).thenReturn("Nguyễn An");
	}

	@Test
	void chosenLeadIsToldUnlessTheyChoseThemselves() {
		notices.leadChosen(event, leadId);
		assertThat(sent.all()).isEmpty();

		notices.leadChosen(event, actorId);
		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactly(leadId);
		assertThat(notice.title()).isEqualTo("Bạn được chọn làm Trưởng BTC Đêm nhạc");
		assertThat(notice.notice().category()).isEqualTo(NotificationCategory.EVENT);
		assertThat(notice.notice().target()).isEqualTo(NotificationTarget.event(clubId, event.getId()));
	}

	@Test
	void cancellationReachesCrewAttendeesAndGuestsOnce() {
		notices.cancelled(event, registrations(), "Phòng bị trùng lịch", actorId);

		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactlyInAnyOrder(staffId, leadId, seatedId, waitingId);
		assertThat(notice.title()).isEqualTo("Sự kiện Đêm nhạc đã bị hủy");
		assertThat(notice.body()).isEqualTo("Lý do: Phòng bị trùng lịch");
		verify(mailOutbox).enqueue(
			new OutgoingMail("khach@example.com", "Sự kiện Đêm nhạc đã bị hủy", "Lý do: Phòng bị trùng lịch"));
		verifyNoMoreInteractions(mailOutbox);
	}

	@Test
	void rescheduleTellsEachGroupWhatTheyHaveToDo() {
		notices.rescheduled(event, change(CONFIRM_BY), registrations());

		assertThat(sent.all()).extracting(Sent::title).containsOnly("Sự kiện dời thời gian: Đêm nhạc");
		assertThat(sent.all()).extracting(Sent::recipients)
			.containsExactly(List.of(seatedId), List.of(waitingId), List.of(staffId, leadId));
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			MOVED + "Hãy xác nhận tham dự trước 10:00 12/11/2026, quá hạn thì đăng ký bị hủy. Lý do: Mưa bão",
			MOVED + "Bạn vẫn giữ thứ tự trong danh sách chờ. Lý do: Mưa bão",
			MOVED + "1 người giữ chỗ cần xác nhận lại trước 10:00 12/11/2026. Lý do: Mưa bão");
		verify(mailOutbox).enqueue(new OutgoingMail("khach@example.com", "Sự kiện Đêm nhạc đổi thời gian",
			"Thời gian mới: 18:00 27/11/2026. Chỗ của bạn vẫn giữ nguyên."));
	}

	@Test
	void rescheduleWithoutAttendeesTellsOnlyTheCrew() {
		notices.rescheduled(event, change(null), List.of());

		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactly(staffId, seatedId, leadId);
		assertThat(notice.body()).isEqualTo(MOVED + "Lý do: Mưa bão");
		verifyNoInteractions(mailOutbox);
	}

	@Test
	void promotionTellsMembersInTheAppAndGuestsByMail() {
		EventRegistration member = registration(waitingId, EventRegistrationStatus.CONFIRMED);
		notices.promoted(event, member);
		notices.promoted(event, guest());

		assertThat(sent.only().recipients()).containsExactly(waitingId);
		assertThat(sent.only().title()).isEqualTo("Bạn đã được nhận chỗ: Đêm nhạc");
		assertThat(sent.only().body()).isEqualTo("Một chỗ vừa trống nên bạn được đôn từ danh sách chờ.");
		assertThat(sent.only().notice().actorId()).isNull();
		verify(mailOutbox).enqueue(new OutgoingMail("khach@example.com", "Bạn đã được nhận chỗ: Đêm nhạc",
			"Một chỗ vừa trống nên bạn được đôn từ danh sách chờ. Mã tham dự: ABC123."));
	}

	@Test
	void expiredConfirmationNamesTheMissedDeadline() {
		EventRegistration registration = registration(seatedId, EventRegistrationStatus.CONFIRMED);
		registration.requireReconfirmation(CONFIRM_BY);

		notices.reconfirmExpired(event, registration);

		assertThat(sent.only().recipients()).containsExactly(seatedId);
		assertThat(sent.only().title()).isEqualTo("Đăng ký đã bị hủy: Đêm nhạc");
		assertThat(sent.only().body()).isEqualTo(
			"Bạn chưa xác nhận tham dự trước hạn 10:00 12/11/2026 sau khi sự kiện dời thời gian.");
	}

	@Test
	void subcommitteeLeadChangeTellsBothPeopleAndSkipsAnUnchangedLead() {
		EventSubcommittee media = EventSubcommittee.create(event.getId(), clubId, "Truyền thông", "", null);
		media.assignLead(staffId);

		notices.subcommitteeLeadChosen(event, media, staffId, "Giữ nguyên", actorId);
		assertThat(sent.all()).isEmpty();

		notices.subcommitteeLeadChosen(event, media, seatedId, "Bận học", actorId);
		assertThat(sent.titlesFor(seatedId)).containsExactly("Bạn thôi làm Trưởng tiểu ban Truyền thông của Đêm nhạc");
		assertThat(sent.titlesFor(staffId)).containsExactly(
			"Bạn được chọn làm Trưởng tiểu ban Truyền thông của Đêm nhạc");
		assertThat(sent.all().getFirst().body()).isEqualTo("Lý do: Bận học");
	}

	@Test
	void addedStaffAreToldTheirRole() {
		EventSubcommittee media = EventSubcommittee.create(event.getId(), clubId, "Truyền thông", "", null);

		notices.staffAdded(event, media, staffId, EventStaffKind.MEMBER, actorId);
		notices.staffAdded(event, media, staffId, EventStaffKind.COLLABORATOR, actorId);
		notices.staffAdded(event, media, staffId, EventStaffKind.CO_HOST, actorId);

		assertThat(sent.titlesFor(staffId)).containsExactly(
			"Bạn được mời vào tiểu ban Truyền thông của Đêm nhạc",
			"Bạn được thêm làm cộng tác viên tiểu ban Truyền thông của Đêm nhạc",
			"Bạn được thêm vào tiểu ban Truyền thông (đồng tổ chức) của Đêm nhạc");
	}

	@Test
	void signupsGoToTheLeadAndDecisionsGoBackToTheVolunteer() {
		EventSubcommittee media = EventSubcommittee.create(event.getId(), clubId, "Truyền thông", "", 1);
		StaffSignupRequest request = StaffSignupRequest.create(event.getId(), UUID.randomUUID(), staffId, "Cho em vào");
		request.reject(actorId, START, "Đủ người rồi");

		notices.signedUp(event, media, actorId);
		notices.signupOverQuota(event, media, "Cho em vào", actorId);
		notices.signupApproved(event, request, "Truyền thông", actorId);
		notices.signupRejected(event, request, "Truyền thông", actorId);

		assertThat(sent.titlesFor(leadId)).containsExactly(
			"Nguyễn An tự đăng ký vào tiểu ban Truyền thông",
			"Yêu cầu vào tiểu ban Truyền thông vượt chỉ tiêu");
		assertThat(sent.titlesFor(staffId)).containsExactly(
			"Trưởng BTC đã nhận bạn vào tiểu ban Truyền thông",
			"Yêu cầu vào tiểu ban Truyền thông không được duyệt");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"", "Nguyễn An: Cho em vào", "", "Lý do: Đủ người rồi");
	}

	@Test
	void signupIsSilentWhenTheEventHasNoLead() {
		ReflectionTestUtils.setField(event, "leadAccountId", null);

		notices.signedUp(event, EventSubcommittee.create(event.getId(), clubId, "Hậu cần", "", null), actorId);

		assertThat(sent.all()).isEmpty();
	}

	@Test
	void coHostInvitationAndRemovalGoToThePartnerBoard() {
		UUID partnerBoardId = UUID.randomUUID();
		EventCoHost coHost = invitation();
		when(clubAccess.holdersOf(partnerClubId, Permission.EVT_13, AccessScope.club()))
			.thenReturn(Set.of(partnerBoardId));

		notices.coHostInvited(event, coHost, actorId);
		coHost.remove(actorId, "Đổi kế hoạch", START);
		notices.coHostRemoved(event, coHost, Set.of(staffId), actorId);

		assertThat(sent.titlesFor(partnerBoardId)).containsExactly(
			"CLB Guitar mời CLB đồng tổ chức Đêm nhạc", "CLB Múa không còn đồng tổ chức Đêm nhạc");
		assertThat(sent.titlesFor(staffId)).containsExactly("Bạn thôi làm nhân sự Đêm nhạc");
		Sent invitation = sent.all().getFirst();
		assertThat(invitation.body()).isEqualTo("Cùng làm nhé");
		assertThat(invitation.notice().clubId()).isEqualTo(partnerClubId);
		assertThat(invitation.notice().target()).isEqualTo(NotificationTarget.eventShared(partnerClubId));
		Sent released = sent.all().getLast();
		assertThat(released.body()).isEqualTo("CLB Múa không còn đồng tổ chức. Lý do: Đổi kế hoạch");
		assertThat(released.notice().target()).isNull();
	}

	@Test
	void coHostAnswerGoesToTheInviterAndTheLead() {
		UUID partnerBoardId = UUID.randomUUID();
		EventCoHost accepted = invitation();
		accepted.accept(partnerBoardId, null, START);
		EventCoHost declined = invitation();
		declined.decline(partnerBoardId, "Trùng lịch thi", START);

		notices.coHostDecided(event, accepted, partnerBoardId);
		notices.coHostDecided(event, declined, partnerBoardId);

		assertThat(sent.all()).allSatisfy(notice ->
			assertThat(notice.recipients()).containsExactly(actorId, leadId));
		assertThat(sent.all()).extracting(Sent::title).containsExactly(
			"CLB Múa nhận lời đồng tổ chức Đêm nhạc", "CLB Múa từ chối đồng tổ chức Đêm nhạc");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"Bạn có thể thêm thành viên của CLB này vào tiểu ban.", "Lý do: Trùng lịch thi");
	}

	private List<EventRegistration> registrations() {
		return List.of(registration(seatedId, EventRegistrationStatus.RECONFIRM_PENDING),
			registration(waitingId, EventRegistrationStatus.WAITLISTED), guest());
	}

	private EventRegistration registration(UUID accountId, EventRegistrationStatus status) {
		return EventRegistration.forMember(event.getId(), clubId, accountId, status, OLD_START);
	}

	private EventRegistration guest() {
		return EventRegistration.forGuest(event.getId(), clubId, "Khách", "khach@example.com", "0900000000",
			"ABC123", EventRegistrationStatus.CONFIRMED, OLD_START);
	}

	private EventCoHost invitation() {
		return EventCoHost.invite(event.getId(), clubId, partnerClubId, "CLB Múa", "Cùng làm nhé", actorId, OLD_START);
	}

	private EventScheduleChange change(Instant confirmBy) {
		return EventScheduleChange.record(event.getId(), OLD_START, OLD_START.plusSeconds(7200), START,
			START.plusSeconds(7200), "Mưa bão", actorId, "Nguyễn An", OLD_START, confirmBy);
	}

	private Event event() {
		Event created = Event.create(clubId, "CLB Guitar", "Đêm nhạc", "", START, START.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường B", null, null, null, true, false, EventStatus.REGISTRATION_OPEN,
			actorId, actorId, leadId);
		ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
		return created;
	}

}
