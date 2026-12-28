package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.notification.entity.DeviceToken;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.OutboxPush;
import com.clubee.server.modules.notification.entity.PushStatus;
import com.clubee.server.modules.notification.repository.DeviceTokenRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import com.clubee.server.modules.notification.repository.OutboxPushRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class PushDispatcherTest {

	private static final Instant NOW = NotificationFixtures.NOW;

	private static final String DEVICE = "fcm:ma-thiet-bi";

	private static final String ACCESS_TOKEN = "ma-truy-cap";

	private final UUID accountId = UUID.randomUUID();

	private final Notification notification = NotificationFixtures.system("Khoản chi cần duyệt", null, NOW);

	private final Deque<OutboxPush> due = new ArrayDeque<>();

	@Mock
	private OutboxPushRepository repository;

	@Mock
	private DeviceTokenRepository devices;

	@Mock
	private NotificationRepository notifications;

	@Mock
	private FcmClient fcm;

	private PushDispatcher dispatcher;

	@BeforeEach
	void setUp() {
		dispatcher = new PushDispatcher(repository, devices, notifications, fcm, Clock.fixed(NOW, ClockConfig.ZONE),
			TransactionOperations.withoutTransaction());
		lenient().when(fcm.isEnabled()).thenReturn(true);
		lenient().when(fcm.accessToken()).thenReturn(Optional.of(ACCESS_TOKEN));
		lenient().when(repository.existsByStatusAndNextAttemptAtLessThanEqual(PushStatus.PENDING, NOW))
			.thenAnswer(invocation -> !due.isEmpty());
		lenient().when(notifications.findById(notification.getId())).thenReturn(Optional.of(notification));
		lenient().when(repository.findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(PushStatus.PENDING, NOW))
			.thenAnswer(invocation -> Optional.ofNullable(due.poll()));
	}

	@Test
	void sentPushIsMarked() {
		OutboxPush push = duePush(DEVICE, accountId);
		when(fcm.send(ACCESS_TOKEN, DEVICE, notification)).thenReturn(PushResult.sent());

		dispatcher.dispatchDue();

		assertThat(push.getStatus()).isEqualTo(PushStatus.SENT);
		assertThat(push.getSentAt()).isEqualTo(NOW);
		assertThat(push.getAttempts()).isEqualTo(1);
		verify(repository).save(push);
		verify(devices, never()).deleteById(any());
	}

	@Test
	void temporaryErrorIsRetriedThreeTimesThenGivenUp() {
		OutboxPush push = duePush(DEVICE, accountId);
		when(fcm.send(ACCESS_TOKEN, DEVICE, notification)).thenReturn(PushResult.retry("UNAVAILABLE", Duration.ZERO));

		for (Duration delay : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))) {
			dispatcher.dispatchDue();
			assertThat(push.getStatus()).isEqualTo(PushStatus.PENDING);
			assertThat(push.getNextAttemptAt()).isEqualTo(NOW.plus(delay));
			due.add(push);
		}
		dispatcher.dispatchDue();

		assertThat(push.getStatus()).isEqualTo(PushStatus.FAILED);
		assertThat(push.getAttempts()).isEqualTo(4);
		assertThat(push.getLastError()).isEqualTo("UNAVAILABLE");
		verify(fcm, times(4)).send(ACCESS_TOKEN, DEVICE, notification);
	}

	@Test
	void longerWaitAskedByFcmWins() {
		OutboxPush patient = duePush("fcm:cho-lau", accountId);
		OutboxPush quick = duePush("fcm:cho-ngan", accountId);
		when(fcm.send(ACCESS_TOKEN, "fcm:cho-lau", notification)).thenReturn(PushResult.retry("QUOTA_EXCEEDED", Duration.ofMinutes(10)));
		when(fcm.send(ACCESS_TOKEN, "fcm:cho-ngan", notification)).thenReturn(PushResult.retry("QUOTA_EXCEEDED", Duration.ofSeconds(5)));

		dispatcher.dispatchDue();

		assertThat(patient.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
		assertThat(quick.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
	}

	@Test
	void deadTokenIsDeletedAfterTheRowIsSaved() {
		OutboxPush push = duePush(DEVICE, accountId);
		when(fcm.send(ACCESS_TOKEN, DEVICE, notification)).thenReturn(PushResult.tokenInvalid("UNREGISTERED"));

		dispatcher.dispatchDue();

		assertThat(push.getStatus()).isEqualTo(PushStatus.FAILED);
		InOrder order = inOrder(repository, devices);
		order.verify(repository).save(push);
		order.verify(devices).deleteById(push.getDeviceTokenId());
	}

	@Test
	void refusedPushStopsButKeepsTheToken() {
		OutboxPush push = duePush(DEVICE, accountId);
		when(fcm.send(ACCESS_TOKEN, DEVICE, notification)).thenReturn(PushResult.rejected("SENDER_ID_MISMATCH"));

		dispatcher.dispatchDue();

		assertThat(push.getStatus()).isEqualTo(PushStatus.FAILED);
		assertThat(push.getAttempts()).isEqualTo(1);
		verify(devices, never()).deleteById(any());
	}

	@Test
	void unreachableFcmLeavesTheOthersForTheNextRun() {
		OutboxPush first = duePush("fcm:1", accountId);
		OutboxPush second = duePush("fcm:2", accountId);
		when(fcm.send(ACCESS_TOKEN, "fcm:1", notification)).thenReturn(PushResult.unreachable("NETWORK"));

		dispatcher.dispatchDue();

		assertThat(first.getStatus()).isEqualTo(PushStatus.PENDING);
		assertThat(first.getAttempts()).isEqualTo(1);
		assertThat(second.getAttempts()).isZero();
		verify(fcm, never()).send(any(), eq("fcm:2"), any());
	}

	@Test
	void missingAccessTokenCountsAsAnAttemptAndStopsTheRun() {
		OutboxPush first = duePush("fcm:1", accountId);
		OutboxPush second = duePush("fcm:2", accountId);
		when(fcm.accessToken()).thenReturn(Optional.empty());

		dispatcher.dispatchDue();

		assertThat(first.getStatus()).isEqualTo(PushStatus.PENDING);
		assertThat(first.getAttempts()).isEqualTo(1);
		assertThat(first.getLastError()).isEqualTo("ACCESS_TOKEN");
		assertThat(second.getAttempts()).isZero();
		verify(fcm, never()).send(any(), any(), any());
	}

	@Test
	void emptyQueueAsksForNoAccessToken() {
		dispatcher.dispatchDue();

		verify(fcm, never()).accessToken();
	}

	@Test
	void unexpectedErrorDoesNotBlockTheNextPush() {
		OutboxPush broken = duePush("fcm:1", accountId);
		OutboxPush next = duePush("fcm:2", accountId);
		when(fcm.send(ACCESS_TOKEN, "fcm:1", notification)).thenThrow(new IllegalStateException("fcm:1"));
		when(fcm.send(ACCESS_TOKEN, "fcm:2", notification)).thenReturn(PushResult.sent());

		dispatcher.dispatchDue();

		assertThat(broken.getStatus()).isEqualTo(PushStatus.PENDING);
		assertThat(broken.getLastError()).isEqualTo("IllegalStateException");
		assertThat(next.getStatus()).isEqualTo(PushStatus.SENT);
	}

	@Test
	void phoneNowUsedByAnotherAccountIsSkipped() {
		OutboxPush push = duePush(DEVICE, UUID.randomUUID());

		dispatcher.dispatchDue();

		assertThat(push.getStatus()).isEqualTo(PushStatus.SKIPPED);
		verify(fcm, never()).send(any(), any(), any());
	}

	@Test
	void withoutKeyTheQueueIsNotTouched() {
		when(fcm.isEnabled()).thenReturn(false);

		dispatcher.dispatchDue();

		verifyNoInteractions(repository, devices, notifications);
	}

	@Test
	void logHasNeitherTokenNorContent(CapturedOutput output) {
		OutboxPush push = duePush(DEVICE, accountId);
		when(fcm.send(ACCESS_TOKEN, DEVICE, notification)).thenReturn(PushResult.tokenInvalid("UNREGISTERED"));

		dispatcher.dispatchDue();

		assertThat(output).contains("Push " + push.getId() + " failed on attempt 1 (UNREGISTERED)")
			.doesNotContain(DEVICE, ACCESS_TOKEN, notification.getTitle(), notification.getBody(), accountId.toString());
	}

	private OutboxPush duePush(String token, UUID deviceOwner) {
		DeviceToken device = newInstance(DeviceToken.class);
		ReflectionTestUtils.setField(device, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(device, "accountId", deviceOwner);
		ReflectionTestUtils.setField(device, "token", token);
		lenient().when(devices.findById(device.getId())).thenReturn(Optional.of(device));
		OutboxPush push = newInstance(OutboxPush.class);
		ReflectionTestUtils.setField(push, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(push, "notificationId", notification.getId());
		ReflectionTestUtils.setField(push, "accountId", accountId);
		ReflectionTestUtils.setField(push, "deviceTokenId", device.getId());
		ReflectionTestUtils.setField(push, "status", PushStatus.PENDING);
		ReflectionTestUtils.setField(push, "nextAttemptAt", NOW);
		due.add(push);
		return push;
	}

	private static <T> T newInstance(Class<T> type) {
		return BeanUtils.instantiateClass(BeanUtils.getResolvableConstructor(type));
	}

}
