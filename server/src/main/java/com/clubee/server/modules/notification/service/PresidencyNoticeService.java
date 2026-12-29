package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.account.api.PresidencyNotice;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import java.util.Collection;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class PresidencyNoticeService implements PresidencyNotice {
	private final NotificationRepository notifications;
	private final NotificationRecipientRepository recipients;
	@Override
	@Transactional
	public void transferred(UUID clubId, UUID successorId, Collection<UUID> audience) {
		var notice = new Notice(clubId, NotificationCategory.POSITION, "Thay đổi chủ nhiệm CLB",
			"CLB đã được chuyển quyền chủ nhiệm.", NotificationTarget.club(clubId), null);
		var saved = notifications.saveAndFlush(Notification.system(notice));
		recipients.saveAll(audience.stream().distinct().map(id -> NotificationRecipient.of(saved.getId(), id, false, false)).toList());
	}
}
