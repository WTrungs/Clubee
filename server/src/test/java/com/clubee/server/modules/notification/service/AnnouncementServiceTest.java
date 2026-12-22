package com.clubee.server.modules.notification.service;

import static com.clubee.server.modules.notification.service.NotificationFixtures.CLUB;
import static com.clubee.server.modules.notification.service.NotificationFixtures.CLUB_ID;
import static com.clubee.server.modules.notification.service.NotificationFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.clubee.server.modules.notification.api.AudienceGroup;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.notification.dto.AnnouncementAudienceResponse;
import com.clubee.server.modules.notification.dto.AnnouncementReceiptResponse;
import com.clubee.server.modules.notification.dto.PinAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementResponse;
import com.clubee.server.modules.notification.dto.SentAnnouncementResponse;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationKind;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AnnouncementServiceTest {

	private final UUID senderId = UUID.randomUUID();

	private final UUID anId = UUID.randomUUID();

	private final UUID binhId = UUID.randomUUID();

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private AnnouncementAudienceSource clubSource;

	@Mock
	private NotifierService notifier;

	@Mock
	private NotificationRepository notificationRepository;

	@Mock
	private NotificationRecipientRepository recipientRepository;

	@Mock
	private AccountDirectory accountDirectory;

	private AnnouncementService service;

	@BeforeEach
	void setUp() {
		lenient().when(clubSource.kind()).thenReturn(AnnouncementAudienceKind.CLUB);
		service = new AnnouncementService(clubQuery, membershipQuery, List.of(clubSource), notifier,
			notificationRepository, recipientRepository, accountDirectory, Clock.fixed(NOW, ZoneOffset.UTC));
		lenient().when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(CLUB));
		lenient().when(clubQuery.namesOf(any())).thenReturn(Map.of(CLUB_ID, "CLB Guitar"));
		givenMember(senderId, MemberStatus.ACTIVE);
	}

	@Test
	void audiencesCountRecipientsWithoutSender() {
		givenClubGroup(senderId, anId, binhId);

		List<AnnouncementAudienceResponse> audiences = service.audiences(CLUB_ID, senderId);

		assertThat(audiences).singleElement().satisfies(audience -> {
			assertThat(audience.kind()).isEqualTo(AnnouncementAudienceKind.CLUB);
			assertThat(audience.label()).isEqualTo("Toàn CLB");
			assertThat(audience.recipientCount()).isEqualTo(2);
		});
	}

	@Test
	void sendChecksMembershipThenAudienceThenScopeThenText() {
		UUID outsider = UUID.randomUUID();
		when(membershipQuery.findCurrent(CLUB_ID, outsider)).thenReturn(Optional.empty());
		assertError(() -> service.send(CLUB_ID, outsider, request("CLUB", CLUB_ID.toString(), "", "")),
			ErrorCode.NOT_A_MEMBER);

		assertThatThrownBy(() -> service.send(CLUB_ID, senderId, request("PARTY", CLUB_ID.toString(), "", "")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("audience"));
		assertThatThrownBy(() -> service.send(CLUB_ID, senderId, new SendAnnouncementRequest(
			new SendAnnouncementRequest.Audience("CLUB", 12), "Họp", "Nội dung", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("audience"));

		when(clubSource.groupsFor(CLUB_ID, senderId)).thenReturn(List.of());
		assertThatThrownBy(() -> service.send(CLUB_ID, senderId, request("CLUB", CLUB_ID.toString(), "", "")))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(error.getDetailKey()).isEqualTo("error.announcement.outOfScope");
			});
		verify(notifier, never()).deliver(any(), any(), any());
	}

	@Test
	void titleAndBodyLengthsAreCountedAfterTrimming() {
		givenClubGroup(senderId, anId);

		assertThatThrownBy(() -> service.send(CLUB_ID, senderId,
			request("CLUB", CLUB_ID.toString(), "  ab  ", "x".repeat(2001))))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getFieldErrorKeys()).containsOnlyKeys("title", "body");
				assertThat(error.getDetailKey()).isEqualTo("validation.announcement.invalid");
			});
	}

	@Test
	void sendWithOnlySenderInGroupHasNoRecipients() {
		givenClubGroup(senderId);
		when(notifier.deliver(any(), eq(senderId), any())).thenReturn(Optional.empty());

		assertError(() -> service.send(CLUB_ID, senderId, request("CLUB", CLUB_ID.toString(), "Họp CLB",
			"Tối thứ Sáu")), ErrorCode.NO_RECIPIENTS);
	}

	@Test
	void sendDeliversManualNoticeToGroup() {
		givenClubGroup(senderId, anId, binhId);
		when(notifier.deliver(any(), eq(senderId), any())).thenAnswer(invocation -> {
			Notification notification = NotificationFixtures.persisted(invocation.getArgument(2), NOW);
			return Optional.of(new Delivery(notification, 2));
		});

		SendAnnouncementResponse response = service.send(CLUB_ID, senderId, new SendAnnouncementRequest(
			new SendAnnouncementRequest.Audience("CLUB", CLUB_ID.toString()), "  Họp CLB  ", " Tối thứ Sáu ",
			true));

		assertThat(response.recipientCount()).isEqualTo(2);
		ArgumentCaptor<Notification> sent = ArgumentCaptor.forClass(Notification.class);
		verify(notifier).deliver(eq(List.of(senderId, anId, binhId)), eq(senderId), sent.capture());
		Notification notification = sent.getValue();
		assertThat(notification.getKind()).isEqualTo(NotificationKind.MANUAL);
		assertThat(notification.getCategory()).isEqualTo(NotificationCategory.ANNOUNCEMENT);
		assertThat(notification.getTitle()).isEqualTo("Họp CLB");
		assertThat(notification.getBody()).isEqualTo("Tối thứ Sáu");
		assertThat(notification.isSendEmail()).isTrue();
		assertThat(notification.getAudienceLabel()).isEqualTo("Toàn CLB");
		assertThat(notification.target().type()).isEqualTo(NotificationTargetType.CLUB);
		assertThat(response.id()).isEqualTo(notification.getId());
	}

	@Test
	void sentListsOnlyClubsStillJoinedWithReadCounts() {
		Notification notification = NotificationFixtures.manual("Họp CLB", senderId, NOW);
		NotificationRecipient read = NotificationFixtures.recipient(notification, anId);
		read.markRead(NOW);
		when(membershipQuery.findCurrentByAccount(senderId))
			.thenReturn(List.of(NotificationFixtures.member(senderId, MemberStatus.ACTIVE)));
		when(notificationRepository.findBySenderIdAndKindAndClubIdInOrderByCreatedAtDescIdDesc(senderId,
			NotificationKind.MANUAL, List.of(CLUB_ID))).thenReturn(List.of(notification));
		when(recipientRepository.findByNotificationIdIn(List.of(notification.getId())))
			.thenReturn(List.of(read, NotificationFixtures.recipient(notification, binhId)));

		PageResponse<SentAnnouncementResponse> page = service.sent(senderId, 0, 0);

		assertThat(page.size()).isEqualTo(AnnouncementService.SENT_PAGE_SIZE);
		assertThat(page.content()).singleElement().satisfies(row -> {
			assertThat(row.clubName()).isEqualTo("CLB Guitar");
			assertThat(row.recipientCount()).isEqualTo(2);
			assertThat(row.readCount()).isEqualTo(1);
			assertThat(row.allowedActions()).containsExactly("PIN");
		});
	}

	@Test
	void receiptsAreForSenderOnlyAndListReadersFirst() {
		Notification notification = givenAnnouncement();
		NotificationRecipient unread = NotificationFixtures.recipient(notification, anId);
		NotificationRecipient read = NotificationFixtures.recipient(notification, binhId);
		read.markRead(NOW);
		when(recipientRepository.findByNotificationId(notification.getId())).thenReturn(List.of(unread, read));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(anId, new PersonName(anId, "Nguyễn An"), binhId,
			new PersonName(binhId, "Đỗ Bình")));

		PageResponse<AnnouncementReceiptResponse> page = service.receipts(CLUB_ID, notification.getId().toString(),
			senderId, null, 0, 0);
		assertThat(page.content()).extracting(row -> row.person().fullName()).containsExactly("Đỗ Bình", "Nguyễn An");
		assertThat(service.receipts(CLUB_ID, notification.getId().toString(), senderId, "false", 0, 0).content())
			.extracting(row -> row.person().id()).containsExactly(anId);

		givenMember(anId, MemberStatus.ACTIVE);
		assertThatThrownBy(() -> service.receipts(CLUB_ID, notification.getId().toString(), anId, null, 0, 0))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.announcement.senderOnly"));
		assertError(() -> service.receipts(CLUB_ID, UUID.randomUUID().toString(), senderId, null, 0, 0),
			ErrorCode.NOTIFICATION_NOT_FOUND);
	}

	@Test
	void pinNeedsBooleanAndTogglesPin() {
		Notification notification = givenAnnouncement();
		when(notificationRepository.saveAndFlush(notification)).thenReturn(notification);

		assertThatThrownBy(() -> service.pin(CLUB_ID, notification.getId().toString(), senderId,
			new PinAnnouncementRequest("yes")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("pinned"));

		SentAnnouncementResponse pinned = service.pin(CLUB_ID, notification.getId().toString(), senderId,
			new PinAnnouncementRequest(true));
		assertThat(pinned.pinned()).isTrue();
		assertThat(pinned.allowedActions()).containsExactly("UNPIN");
		assertThat(notification.getPinnedAt()).isEqualTo(NOW);

		assertThat(service.pin(CLUB_ID, notification.getId().toString(), senderId,
			new PinAnnouncementRequest(false)).pinned()).isFalse();
	}

	private Notification givenAnnouncement() {
		Notification notification = NotificationFixtures.manual("Họp CLB", senderId, NOW);
		lenient().when(notificationRepository.findByIdAndClubIdAndKind(any(), eq(CLUB_ID),
			eq(NotificationKind.MANUAL))).thenReturn(Optional.empty());
		when(notificationRepository.findByIdAndClubIdAndKind(notification.getId(), CLUB_ID, NotificationKind.MANUAL))
			.thenReturn(Optional.of(notification));
		return notification;
	}

	private void givenClubGroup(UUID... recipients) {
		when(clubSource.groupsFor(CLUB_ID, senderId)).thenReturn(List.of(new AudienceGroup(
			AnnouncementAudienceKind.CLUB, CLUB_ID, "Toàn CLB", List.of(recipients))));
	}

	private void givenMember(UUID accountId, MemberStatus status) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, accountId))
			.thenReturn(Optional.of(NotificationFixtures.member(accountId, status)));
	}

	private static SendAnnouncementRequest request(String kind, String scopeId, String title, String body) {
		return new SendAnnouncementRequest(new SendAnnouncementRequest.Audience(kind, scopeId), title, body, null);
	}

	private static void assertError(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
