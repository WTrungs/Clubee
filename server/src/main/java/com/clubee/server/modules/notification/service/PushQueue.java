package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.notification.repository.DeviceTokenRepository;
import com.clubee.server.modules.notification.repository.OutboxPushRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class PushQueue {

	private final FcmClient fcm;

	private final DeviceTokenRepository devices;

	private final OutboxPushRepository repository;

	private final AccountDirectory accountDirectory;

	private final Clock clock;

	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueue(UUID notificationId, Collection<UUID> accountIds) {
		if (accountIds.isEmpty() || !fcm.isEnabled()) {
			return;
		}
		List<UUID> withDevice = devices.findAccountIdsWithDevice(accountIds);
		if (withDevice.isEmpty()) {
			return;
		}
		Set<UUID> active = accountDirectory.activeContactsOf(withDevice).keySet();
		if (!active.isEmpty()) {
			repository.enqueue(notificationId, active, clock.instant());
		}
	}

}
