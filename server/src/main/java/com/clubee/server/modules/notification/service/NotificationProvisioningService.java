package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationProvisioning;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationPreference;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationPreferenceRepository;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class NotificationProvisioningService implements NotificationProvisioning {

	private final NotificationRepository notificationRepository;

	private final NotificationRecipientRepository recipientRepository;

	private final NotificationPreferenceRepository preferenceRepository;

	@Override
	@Transactional
	public void addSystemNotificationIfMissing(Notice notice, List<RecipientSeed> recipients) {
		if (notificationRepository.existsByClubIdAndTitle(notice.clubId(), notice.title())) {
			return;
		}
		Notification saved = notificationRepository.saveAndFlush(Notification.system(notice));
		saveRecipients(saved.getId(), recipients);
	}

	@Override
	@Transactional
	public void addManualAnnouncementIfMissing(Notice notice, AnnouncementAudienceKind audienceKind,
		UUID audienceScopeId, String audienceLabel, UUID pinnedBy, Instant pinnedAt, List<RecipientSeed> recipients) {
		if (notificationRepository.existsByClubIdAndTitle(notice.clubId(), notice.title())) {
			return;
		}
		Notification notification = Notification.manual(notice, false, audienceKind, audienceScopeId, audienceLabel);
		if (pinnedBy != null && pinnedAt != null) {
			notification.pin(pinnedBy, pinnedAt);
		}
		Notification saved = notificationRepository.saveAndFlush(notification);
		saveRecipients(saved.getId(), recipients);
	}

	@Override
	@Transactional
	public void seedPreferenceIfMissing(UUID accountId, Map<String, Object> channels) {
		if (preferenceRepository.findByAccountId(accountId).isPresent()) {
			return;
		}
		NotificationPreference pref = NotificationPreference.of(accountId);
		pref.change(channels);
		preferenceRepository.saveAndFlush(pref);
	}

	private void saveRecipients(UUID notificationId, List<RecipientSeed> recipients) {
		for (RecipientSeed r : recipients) {
			NotificationRecipient entry = NotificationRecipient.of(notificationId, r.accountId(), false, true);
			if (r.readAt() != null) {
				entry.markRead(r.readAt());
			}
			recipientRepository.saveAndFlush(entry);
		}
	}

}
