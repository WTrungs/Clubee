package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationPreference;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationPreferenceRepository;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class NotifierService implements Notifier {

	private final NotificationRepository notificationRepository;

	private final NotificationRecipientRepository recipientRepository;

	private final NotificationPreferenceRepository preferenceRepository;

	private final AccountDirectory accountDirectory;

	private final NotificationMails mails;

	private final PushQueue pushQueue;

	@Override
	@Transactional
	public void notify(Collection<UUID> recipients, Notice notice) {
		deliver(recipients, notice.actorId(), Notification.system(notice));
	}

	@Transactional
	Optional<Delivery> deliver(Collection<UUID> candidates, UUID actorId, Notification notification) {
		List<UUID> recipients = candidates.stream()
			.filter(Objects::nonNull)
			.filter(id -> !id.equals(actorId))
			.distinct()
			.toList();
		if (recipients.isEmpty()) {
			return Optional.empty();
		}
		Notification saved = notificationRepository.saveAndFlush(notification);
		Map<UUID, NotificationPreference> preferences = preferenceRepository.findByAccountIdIn(recipients).stream()
			.collect(Collectors.toMap(NotificationPreference::getAccountId, Function.identity()));
		boolean emailAllowed = !saved.isManual() || saved.isSendEmail();
		List<NotificationRecipient> rows = recipients.stream()
			.map(accountId -> {
				NotificationChannels.Channel channel = NotificationChannels.of(preferences.get(accountId),
					saved.getCategory());
				return NotificationRecipient.of(saved.getId(), accountId, emailAllowed && channel.email(),
					channel.push());
			})
			.toList();
		recipientRepository.saveAll(rows);
		List<UUID> mailTo = rows.stream().filter(NotificationRecipient::isEmail).map(NotificationRecipient::getAccountId)
			.toList();
		if (!mailTo.isEmpty()) {
			accountDirectory.activeContactsOf(mailTo).values().forEach(contact -> mails.send(contact, saved));
		}
		pushQueue.enqueue(saved.getId(),
			rows.stream().filter(NotificationRecipient::isPush).map(NotificationRecipient::getAccountId).toList());
		return Optional.of(new Delivery(saved, rows.size()));
	}

}
