package com.clubee.server.modules.notification.service;

import static com.clubee.server.modules.notification.service.NotificationFixtures.CLUB_ID;
import static com.clubee.server.modules.notification.service.NotificationFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.notification.dto.NotificationDetailResponse;
import com.clubee.server.modules.notification.dto.NotificationSummaryResponse;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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
class NotificationServiceTest {

	private final UUID meId = UUID.randomUUID();

	private final UUID senderId = UUID.randomUUID();

	private final List<Notification> notifications = new ArrayList<>();

	private final List<NotificationRecipient> recipients = new ArrayList<>();

	@Mock
	private NotificationRepository notificationRepository;

	@Mock
	private NotificationRecipientRepository recipientRepository;

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private AnnouncementAudienceSource clubSource;

	@Mock
	private NotificationTargetGuard guard;

	private NotificationService service;

	@BeforeEach
	void setUp() {
		when(clubSource.kind()).thenReturn(AnnouncementAudienceKind.CLUB);
		service = new NotificationService(notificationRepository, recipientRepository, clubQuery, membershipQuery,
			accountDirectory, List.of(clubSource), List.of(guard), Clock.fixed(NOW, java.time.ZoneOffset.UTC));
		lenient().when(recipientRepository.findByAccountId(meId)).thenReturn(recipients);
		lenient().when(notificationRepository.findByIdIn(any())).thenAnswer(invocation -> {
			List<UUID> ids = invocation.getArgument(0);
			return notifications.stream().filter(notification -> ids.contains(notification.getId())).toList();
		});
		lenient().when(clubQuery.namesOf(any())).thenReturn(Map.of(CLUB_ID, "CLB Guitar"));
	}

	@Test
	void inboxPutsPinnedFirstThenNewest() {
		Notification older = given(NotificationFixtures.system("Khoản chi cần duyệt", senderId, NOW.minusSeconds(60)));
		Notification newer = given(NotificationFixtures.system("Khoản chi đã duyệt", senderId, NOW));
		Notification pinned = given(NotificationFixtures.manual("Lịch họp", senderId, NOW.minusSeconds(3600)));
		pinned.pin(senderId, NOW);

		PageResponse<NotificationSummaryResponse> page = service.list(meId, null, null, null, 0, 0);

		assertThat(page.content()).extracting(NotificationSummaryResponse::id)
			.containsExactly(pinned.getId(), newer.getId(), older.getId());
		assertThat(page.size()).isEqualTo(NotificationService.PAGE_SIZE);
		assertThat(page.content().getFirst().clubName()).isEqualTo("CLB Guitar");
	}

	@Test
	void filtersByCategoryUnreadAndKeywordInTitleOrClub() {
		given(NotificationFixtures.system("Khoản chi cần duyệt", senderId, NOW));
		Notification read = given(NotificationFixtures.manual("Lịch họp", senderId, NOW));
		recipientOf(read).markRead(NOW);

		assertThat(service.list(meId, "ANNOUNCEMENT", null, null, 0, 20).content()).hasSize(1);
		assertThat(service.list(meId, null, "true", null, 0, 20).content())
			.extracting(NotificationSummaryResponse::title).containsExactly("Khoản chi cần duyệt");
		assertThat(service.list(meId, null, null, "lich hop", 0, 20).content()).hasSize(1);
		assertThat(service.list(meId, null, null, "guitar", 0, 20).content()).hasSize(2);
	}

	@Test
	void unknownCategoryIsRejected() {
		assertThatThrownBy(() -> service.list(meId, "PARTY", null, null, 0, 20))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getDetailKey()).isEqualTo("validation.notification.category");
			});
	}

	@Test
	void onlyRecipientsCanOpenNotice() {
		Notification notification = NotificationFixtures.system("Khoản chi", senderId, NOW);

		assertError(() -> service.get(meId, notification.getId().toString()), ErrorCode.NOTIFICATION_NOT_FOUND);
		assertError(() -> service.get(meId, "abc"), ErrorCode.NOTIFICATION_NOT_FOUND);
	}

	@Test
	void formerMemberCannotOpenClubAnnouncement() {
		Notification notification = given(NotificationFixtures.manual("Lịch họp", senderId, NOW));
		givenOwn(notification);
		when(membershipQuery.findCurrent(CLUB_ID, meId))
			.thenReturn(Optional.of(NotificationFixtures.member(meId, MemberStatus.LEFT)));

		assertThatThrownBy(() -> service.get(meId, notification.getId().toString()))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER);
				assertThat(error.getDetailKey()).isEqualTo("error.notification.notMember");
				assertThat(error.getDetailArgs()).containsExactly("CLB Guitar");
			});
	}

	@Test
	void memberOutsideTheGroupGetsNotInAudience() {
		Notification notification = given(NotificationFixtures.persisted(Notification.manual(
			NotificationFixtures.notice(NotificationCategory.ANNOUNCEMENT, "Họp ban", senderId), false,
			AnnouncementAudienceKind.DEPARTMENT, UUID.randomUUID(), "Ban Truyền thông"), NOW));
		givenOwn(notification);
		when(membershipQuery.findCurrent(CLUB_ID, meId))
			.thenReturn(Optional.of(NotificationFixtures.member(meId, MemberStatus.ACTIVE)));

		assertThatThrownBy(() -> service.get(meId, notification.getId().toString()))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_IN_AUDIENCE);
				assertThat(error.getDetailArgs()).containsExactly("ban");
			});
	}

	@Test
	void guardCanHideFinanceNotice() {
		UUID transactionId = UUID.randomUUID();
		Notification notification = given(NotificationFixtures.persisted(Notification.system(new Notice(CLUB_ID,
			NotificationCategory.FINANCE, "Khoản chi cần duyệt", "", NotificationTarget.finance(CLUB_ID,
				transactionId), senderId)), NOW));
		givenOwn(notification);
		when(guard.types()).thenReturn(Set.of(NotificationTargetType.FINANCE));
		when(guard.denialOf(meId, NotificationTarget.finance(CLUB_ID, transactionId)))
			.thenReturn(Optional.of("error.notification.financeHidden"));

		assertThatThrownBy(() -> service.get(meId, notification.getId().toString()))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(error.getDetailKey()).isEqualTo("error.notification.financeHidden");
			});
	}

	@Test
	void detailCarriesBodyAndSender() {
		Notification notification = given(NotificationFixtures.manual("Lịch họp", senderId, NOW));
		givenOwn(notification);
		when(membershipQuery.findCurrent(CLUB_ID, meId))
			.thenReturn(Optional.of(NotificationFixtures.member(meId, MemberStatus.ACTIVE)));
		when(clubSource.contains(CLUB_ID, CLUB_ID, meId)).thenReturn(true);
		when(guard.types()).thenReturn(Set.of(NotificationTargetType.FINANCE));
		when(accountDirectory.namesOf(List.of(senderId))).thenReturn(Map.of(senderId,
			new PersonName(senderId, "Lê Chủ Nhiệm")));

		NotificationDetailResponse detail = service.get(meId, notification.getId().toString());

		assertThat(detail.body()).isEqualTo("Nội dung");
		assertThat(detail.sender().fullName()).isEqualTo("Lê Chủ Nhiệm");
		verify(guard, never()).denialOf(any(), any());
	}

	@Test
	void readingTwiceKeepsFirstReadTime() {
		Notification notification = given(NotificationFixtures.system("Khoản chi", senderId, NOW));
		NotificationRecipient recipient = givenOwn(notification);
		Instant first = NOW.minusSeconds(600);
		recipient.markRead(first);

		NotificationSummaryResponse summary = service.markRead(meId, notification.getId().toString());

		assertThat(summary.readAt()).isEqualTo(first);
		verify(recipientRepository, never()).markRead(any(), any());
	}

	@Test
	void firstReadIsWrittenOnlyWhileStillUnread() {
		Notification notification = given(NotificationFixtures.system("Khoản chi", senderId, NOW));
		NotificationRecipient recipient = givenOwn(notification);
		NotificationRecipient reloaded = NotificationFixtures.recipient(notification, meId);
		reloaded.markRead(NOW);
		when(recipientRepository.findByNotificationIdAndAccountId(notification.getId(), meId))
			.thenReturn(Optional.of(recipient), Optional.of(reloaded));

		NotificationSummaryResponse summary = service.markRead(meId, notification.getId().toString());

		verify(recipientRepository).markRead(recipient.getId(), NOW);
		assertThat(summary.readAt()).isEqualTo(NOW);
	}

	private Notification given(Notification notification) {
		notifications.add(notification);
		NotificationRecipient recipient = NotificationFixtures.recipient(notification, meId);
		recipients.add(recipient);
		return notification;
	}

	private NotificationRecipient givenOwn(Notification notification) {
		NotificationRecipient recipient = recipientOf(notification);
		when(recipientRepository.findByNotificationIdAndAccountId(notification.getId(), meId))
			.thenReturn(Optional.of(recipient));
		return recipient;
	}

	private NotificationRecipient recipientOf(Notification notification) {
		return recipients.stream().filter(row -> row.getNotificationId().equals(notification.getId())).findFirst()
			.orElseThrow();
	}

	private static void assertError(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
