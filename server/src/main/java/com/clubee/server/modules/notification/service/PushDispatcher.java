package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.entity.DeviceToken;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.OutboxPush;
import com.clubee.server.modules.notification.entity.PushStatus;
import com.clubee.server.modules.notification.repository.DeviceTokenRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import com.clubee.server.modules.notification.repository.OutboxPushRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

@Slf4j
@Service
@RequiredArgsConstructor
public class PushDispatcher {

	private static final int BATCH_SIZE = 20;

	private final OutboxPushRepository repository;

	private final DeviceTokenRepository devices;

	private final NotificationRepository notifications;

	private final FcmClient fcm;

	private final Clock clock;

	private final TransactionOperations transactions;

	public void dispatchDue() {
		if (!fcm.isEnabled()) {
			return;
		}
		for (int sent = 0; sent < BATCH_SIZE; sent++) {
			if (!repository.existsByStatusAndNextAttemptAtLessThanEqual(PushStatus.PENDING, clock.instant())) {
				return;
			}
			Optional<String> accessToken = fcm.accessToken();
			Attempt attempt = transactions.execute(status -> sendNextDue(accessToken));
			if (attempt == null || attempt.outcome() == PushOutcome.UNREACHABLE) {
				return;
			}
			if (attempt.outcome() == PushOutcome.TOKEN_INVALID) {
				transactions.executeWithoutResult(status -> devices.deleteById(attempt.deviceTokenId()));
			}
		}
	}

	private Attempt sendNextDue(Optional<String> accessToken) {
		return repository
			.findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(PushStatus.PENDING, clock.instant())
			.map(push -> {
				PushOutcome outcome = send(push, accessToken);
				repository.save(push);
				return new Attempt(push.getDeviceTokenId(), outcome);
			})
			.orElse(null);
	}

	private PushOutcome send(OutboxPush push, Optional<String> accessToken) {
		Optional<DeviceToken> device = devices.findById(push.getDeviceTokenId())
			.filter(owned -> owned.getAccountId().equals(push.getAccountId()));
		Optional<Notification> notification = notifications.findById(push.getNotificationId());
		if (device.isEmpty() || notification.isEmpty()) {
			push.markSkipped();
			return PushOutcome.SKIPPED;
		}
		PushResult result = accessToken.map(granted -> call(granted, device.get(), notification.get()))
			.orElseGet(() -> PushResult.unreachable("ACCESS_TOKEN"));
		switch (result.outcome()) {
			case SENT -> push.markSent(clock.instant());
			case RETRY, UNREACHABLE -> push.markRetry(clock.instant(), result.error(), result.retryAfter());
			default -> push.markFailed(result.error());
		}
		if (result.outcome() != PushOutcome.SENT) {
			log.warn("Push {} failed on attempt {} ({})", push.getId(), push.getAttempts(), result.error());
		}
		return result.outcome();
	}

	private PushResult call(String accessToken, DeviceToken device, Notification notification) {
		try {
			return fcm.send(accessToken, device.getToken(), notification);
		}
		catch (RuntimeException ex) {
			return PushResult.retry(ex.getClass().getSimpleName(), Duration.ZERO);
		}
	}

	private record Attempt(UUID deviceTokenId, PushOutcome outcome) {
	}

}
