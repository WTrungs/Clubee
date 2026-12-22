package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.entity.NotificationPreference;
import java.util.List;
import java.util.Map;

final class NotificationChannels {

	static final List<NotificationCategory> PREFERENCE_CATEGORIES = List.of(NotificationCategory.ANNOUNCEMENT,
		NotificationCategory.TASK, NotificationCategory.EVENT, NotificationCategory.SESSION,
		NotificationCategory.FINANCE, NotificationCategory.POSITION, NotificationCategory.TERM,
		NotificationCategory.MEMBERSHIP, NotificationCategory.RECRUITMENT, NotificationCategory.ASSET);

	static final Channel ALL_ON = new Channel(true, true);

	private NotificationChannels() {
	}

	static Channel of(NotificationPreference preference, NotificationCategory category) {
		if (preference == null) {
			return ALL_ON;
		}
		Object raw = preference.getChannels().get(category.name());
		if (raw instanceof Map<?, ?> values && values.get("email") instanceof Boolean email
			&& values.get("push") instanceof Boolean push) {
			return new Channel(email, push);
		}
		return ALL_ON;
	}

	record Channel(boolean email, boolean push) {
	}

}
