package com.clubee.server.modules.notification.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.api.AccountContact;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.notification.repository.DeviceTokenRepository;
import com.clubee.server.modules.notification.repository.OutboxPushRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PushQueueTest {

	private final UUID notificationId = UUID.randomUUID();

	private final UUID anId = UUID.randomUUID();

	private final UUID binhId = UUID.randomUUID();

	private final UUID chiId = UUID.randomUUID();

	@Mock
	private FcmClient fcm;

	@Mock
	private DeviceTokenRepository devices;

	@Mock
	private OutboxPushRepository repository;

	@Mock
	private AccountDirectory accountDirectory;

	private PushQueue queue;

	@BeforeEach
	void setUp() {
		queue = new PushQueue(fcm, devices, repository, accountDirectory,
			Clock.fixed(NotificationFixtures.NOW, ClockConfig.ZONE));
	}

	@Test
	void onlyActiveAccountsWithAPhoneAreQueued() {
		when(fcm.isEnabled()).thenReturn(true);
		when(devices.findAccountIdsWithDevice(List.of(anId, binhId, chiId))).thenReturn(List.of(anId, binhId));
		when(accountDirectory.activeContactsOf(List.of(anId, binhId)))
			.thenReturn(Map.of(anId, new AccountContact(anId, "Nguyễn An", "an@example.com")));

		queue.enqueue(notificationId, List.of(anId, binhId, chiId));

		verify(repository).enqueue(notificationId, Set.of(anId), NotificationFixtures.NOW);
	}

	@Test
	void nobodyHasAPhone() {
		when(fcm.isEnabled()).thenReturn(true);
		when(devices.findAccountIdsWithDevice(List.of(anId))).thenReturn(List.of());

		queue.enqueue(notificationId, List.of(anId));

		verifyNoInteractions(accountDirectory, repository);
	}

	@Test
	void lockedAccountsAreLeftOut() {
		when(fcm.isEnabled()).thenReturn(true);
		when(devices.findAccountIdsWithDevice(List.of(anId))).thenReturn(List.of(anId));
		when(accountDirectory.activeContactsOf(List.of(anId))).thenReturn(Map.of());

		queue.enqueue(notificationId, List.of(anId));

		verify(repository, never()).enqueue(any(), any(), any());
	}

	@Test
	void withoutKeyNothingIsQueued() {
		queue.enqueue(notificationId, List.of(anId));

		verifyNoInteractions(devices, accountDirectory, repository);
	}

}
