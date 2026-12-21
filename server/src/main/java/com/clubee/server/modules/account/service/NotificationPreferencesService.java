package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.NotificationCategory;
import com.clubee.server.modules.account.dto.NotificationChannelPreference;
import com.clubee.server.modules.account.dto.NotificationPreferencesResponse;
import com.clubee.server.modules.account.dto.UpdateNotificationPreferencesRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationPreferencesService {

	private final AccountRepository accounts;
	private final AccountService accountService;
	private final Clock clock;

	@Transactional(readOnly = true)
	public NotificationPreferencesResponse get(UUID accountId) {
		return describe(accountService.getCurrent(accountId));
	}

	@Transactional
	public NotificationPreferencesResponse update(UUID accountId, UpdateNotificationPreferencesRequest request) {
		Account account = accounts.findForUpdateById(accountId)
			.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
		if (request.version() == null || request.version() != account.getNotificationVersion()) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.account.version.notifications");
		}
		Map<NotificationCategory, NotificationChannelPreference> values = new EnumMap<>(NotificationCategory.class);
		if (request.categories() == null || request.categories().size() != NotificationCategory.values().length) {
			throw invalidCategories();
		}
		for (NotificationChannelPreference entry : request.categories()) {
			if (entry == null || entry.category() == null || entry.email() == null || entry.push() == null
					|| values.put(entry.category(), entry) != null) {
				throw invalidCategories();
			}
		}
		StringBuilder channels = new StringBuilder();
		for (NotificationCategory category : NotificationCategory.values()) {
			NotificationChannelPreference entry = values.get(category);
			if (entry == null) {
				throw invalidCategories();
			}
			channels.append(entry.email() ? '1' : '0').append(entry.push() ? '1' : '0');
		}
		account.updateNotificationPreferences(channels.toString(), clock.instant());
		return describe(accounts.saveAndFlush(account));
	}

	private NotificationPreferencesResponse describe(Account account) {
		String channels = account.getNotificationChannels();
		List<NotificationChannelPreference> categories = new ArrayList<>();
		NotificationCategory[] all = NotificationCategory.values();
		for (int i = 0; i < all.length; i++) {
			categories.add(new NotificationChannelPreference(all[i], channels == null || channels.charAt(i * 2) == '1',
				channels == null || channels.charAt(i * 2 + 1) == '1'));
		}
		return new NotificationPreferencesResponse(categories, account.getNotificationUpdatedAt(),
			account.getNotificationVersion());
	}

	private BusinessException invalidCategories() {
		return new BusinessException(ErrorCode.VALIDATION)
			.withDetail("error.account.notifications.invalid")
			.withFieldError("categories", "validation.notifications.categories.invalid");
	}
}
