package com.clubee.server.modules.notification.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.dto.ChannelPreferenceResponse;
import com.clubee.server.modules.notification.dto.NotificationPreferencesResponse;
import com.clubee.server.modules.notification.dto.UpdateNotificationPreferencesRequest;
import com.clubee.server.modules.notification.entity.NotificationPreference;
import com.clubee.server.modules.notification.repository.NotificationPreferenceRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationPreferenceService {

	private final NotificationPreferenceRepository repository;

	@Transactional(readOnly = true)
	public NotificationPreferencesResponse get(UUID accountId) {
		return toResponse(repository.findByAccountId(accountId).orElse(null));
	}

	@Transactional
	public NotificationPreferencesResponse update(UUID accountId, UpdateNotificationPreferencesRequest request) {
		Optional<NotificationPreference> existing = repository.findByAccountId(accountId);
		long current = existing.map(NotificationPreference::getRevision).orElse(0L);
		if (request.version() == null || request.version() != current) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT)
				.withDetail("error.notification.version.preferences");
		}
		List<UpdateNotificationPreferencesRequest.Channel> sent = request.categories() == null ? List.of()
			: request.categories();
		if (!valid(sent)) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("validation.notification.preferences")
				.withFieldError("categories", "validation.notification.categories");
		}
		Map<String, Object> channels = new LinkedHashMap<>();
		for (NotificationCategory category : NotificationChannels.PREFERENCE_CATEGORIES) {
			sent.stream().filter(item -> category.name().equals(item.category())).findFirst()
				.ifPresent(item -> channels.put(category.name(), Map.of("email", item.email(), "push", item.push())));
		}
		NotificationPreference preference = existing.orElseGet(() -> NotificationPreference.of(accountId));
		preference.change(channels);
		try {
			return toResponse(repository.saveAndFlush(preference));
		}
		catch (DataIntegrityViolationException ex) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.notification.version.preferences");
		}
	}

	private static boolean valid(List<UpdateNotificationPreferencesRequest.Channel> sent) {
		if (sent.size() != NotificationChannels.PREFERENCE_CATEGORIES.size() || sent.stream().anyMatch(Objects::isNull)) {
			return false;
		}
		boolean eachOnce = NotificationChannels.PREFERENCE_CATEGORIES.stream()
			.allMatch(category -> sent.stream().filter(item -> category.name().equals(item.category())).count() == 1);
		return eachOnce && sent.stream().allMatch(item -> item.email() instanceof Boolean
			&& item.push() instanceof Boolean);
	}

	private static NotificationPreferencesResponse toResponse(NotificationPreference preference) {
		List<ChannelPreferenceResponse> categories = NotificationChannels.PREFERENCE_CATEGORIES.stream()
			.map(category -> {
				NotificationChannels.Channel channel = NotificationChannels.of(preference, category);
				return new ChannelPreferenceResponse(category, channel.email(), channel.push());
			})
			.toList();
		return preference == null ? new NotificationPreferencesResponse(categories, null, 0)
			: new NotificationPreferencesResponse(categories, preference.getUpdatedAt(), preference.getRevision());
	}

}
