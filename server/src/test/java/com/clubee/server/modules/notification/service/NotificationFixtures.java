package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

final class NotificationFixtures {

	static final UUID CLUB_ID = UUID.randomUUID();

	static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	static final ClubSnapshot CLUB = new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), false);

	private NotificationFixtures() {
	}

	static Notice notice(NotificationCategory category, String title, UUID actorId) {
		return new Notice(CLUB_ID, category, title, "Nội dung", NotificationTarget.club(CLUB_ID), actorId);
	}

	static Notification system(String title, UUID actorId, Instant createdAt) {
		return persisted(Notification.system(notice(NotificationCategory.FINANCE, title, actorId)), createdAt);
	}

	static Notification manual(String title, UUID senderId, Instant createdAt) {
		return persisted(Notification.manual(notice(NotificationCategory.ANNOUNCEMENT, title, senderId), false,
			AnnouncementAudienceKind.CLUB, CLUB_ID, "Toàn CLB"), createdAt);
	}

	static Notification persisted(Notification notification, Instant createdAt) {
		ReflectionTestUtils.setField(notification, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(notification, "createdAt", createdAt);
		return notification;
	}

	static NotificationRecipient recipient(Notification notification, UUID accountId) {
		NotificationRecipient recipient = NotificationRecipient.of(notification.getId(), accountId, true, true);
		ReflectionTestUtils.setField(recipient, "id", UUID.randomUUID());
		return recipient;
	}

	static MembershipView member(UUID accountId, MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, status, LocalDate.of(2025, 9, 1));
	}

}
