package com.clubee.server.modules.notification.service;

import static com.clubee.server.modules.notification.service.NotificationFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.AccountContact;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationKind;
import com.clubee.server.modules.notification.entity.NotificationPreference;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationPreferenceRepository;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.util.Arrays;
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
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class NotifierServiceTest {

	private final UUID actorId = UUID.randomUUID();

	private final UUID anId = UUID.randomUUID();

	private final UUID binhId = UUID.randomUUID();

	@Mock
	private NotificationRepository notificationRepository;

	@Mock
	private NotificationRecipientRepository recipientRepository;

	@Mock
	private NotificationPreferenceRepository preferenceRepository;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private NotificationMails mails;

	@Mock
	private PushQueue pushQueue;

	private NotifierService notifier;

	@BeforeEach
	void setUp() {
		notifier = new NotifierService(notificationRepository, recipientRepository, preferenceRepository,
			accountDirectory, mails, pushQueue);
	}

	@Test
	void actorNullsAndDuplicatesAreDropped() {
		givenSaved();
		when(accountDirectory.activeContactsOf(anyCollection())).thenReturn(Map.of());

		notifier.notify(Arrays.asList(anId, null, anId, actorId),
			NotificationFixtures.notice(NotificationCategory.FINANCE, "Khoản chi cần duyệt", actorId));

		assertThat(savedRows()).extracting(NotificationRecipient::getAccountId).containsExactly(anId);
		ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
		verify(notificationRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getKind()).isEqualTo(NotificationKind.SYSTEM);
		assertThat(saved.getValue().getClubId()).isEqualTo(CLUB_ID);
	}

	@Test
	void nobodyLeftMeansNothingIsWritten() {
		notifier.notify(List.of(actorId),
			NotificationFixtures.notice(NotificationCategory.FINANCE, "Khoản chi cần duyệt", actorId));

		verifyNoInteractions(notificationRepository, recipientRepository, mails, pushQueue);
	}

	@Test
	void channelsFollowPreferencesAndOnlyEmailRecipientsGetMail() {
		givenSaved();
		NotificationPreference binhPreference = NotificationPreference.of(binhId);
		binhPreference.change(Map.of("FINANCE", Map.of("email", false, "push", true)));
		when(preferenceRepository.findByAccountIdIn(List.of(anId, binhId))).thenReturn(List.of(binhPreference));
		AccountContact an = new AccountContact(anId, "Nguyễn An", "an@example.com");
		when(accountDirectory.activeContactsOf(List.of(anId))).thenReturn(Map.of(anId, an));

		notifier.notify(List.of(anId, binhId),
			NotificationFixtures.notice(NotificationCategory.FINANCE, "Khoản chi cần duyệt", actorId));

		List<NotificationRecipient> rows = savedRows();
		assertThat(rows).extracting(NotificationRecipient::isEmail).containsExactly(true, false);
		assertThat(rows).extracting(NotificationRecipient::isPush).containsExactly(true, true);
		verify(mails).send(eq(an), any(Notification.class));
		verifyNoMoreInteractions(mails);
	}

	@Test
	void onlyRecipientsWithPushOnAreQueued() {
		givenSaved();
		NotificationPreference binhPreference = NotificationPreference.of(binhId);
		binhPreference.change(Map.of("FINANCE", Map.of("email", false, "push", false)));
		when(preferenceRepository.findByAccountIdIn(List.of(anId, binhId))).thenReturn(List.of(binhPreference));
		when(accountDirectory.activeContactsOf(List.of(anId))).thenReturn(Map.of());

		notifier.notify(List.of(anId, binhId),
			NotificationFixtures.notice(NotificationCategory.FINANCE, "Khoản chi cần duyệt", actorId));

		UUID notificationId = savedRows().getFirst().getNotificationId();
		verify(pushQueue).enqueue(notificationId, List.of(anId));
	}

	@Test
	void manualNoticeMailsOnlyWhenSenderAsks() {
		givenSaved();

		Optional<Delivery> delivery = notifier.deliver(List.of(anId, binhId), actorId,
			Notification.manual(NotificationFixtures.notice(NotificationCategory.ANNOUNCEMENT, "Họp CLB", actorId),
				false, AnnouncementAudienceKind.CLUB, CLUB_ID, "Toàn CLB"));

		assertThat(delivery).hasValueSatisfying(value -> assertThat(value.recipientCount()).isEqualTo(2));
		assertThat(savedRows()).noneMatch(NotificationRecipient::isEmail);
		verify(accountDirectory, never()).activeContactsOf(anyCollection());
		verifyNoInteractions(mails);
	}

	private void givenSaved() {
		when(notificationRepository.saveAndFlush(any())).thenAnswer(invocation -> {
			Notification notification = invocation.getArgument(0);
			ReflectionTestUtils.setField(notification, "id", UUID.randomUUID());
			return notification;
		});
	}

	@SuppressWarnings("unchecked")
	private List<NotificationRecipient> savedRows() {
		ArgumentCaptor<List<NotificationRecipient>> rows = ArgumentCaptor.forClass(List.class);
		verify(recipientRepository).saveAll(rows.capture());
		return rows.getValue();
	}

}
