package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.NotificationCategory;
import com.clubee.server.modules.account.dto.NotificationChannelPreference;
import com.clubee.server.modules.account.dto.UpdateNotificationPreferencesRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationPreferencesServiceTest {

	private final UUID accountId = UUID.randomUUID();
	private final Account account = Account.register("an@example.com", "Nguyễn An", "hash");
	private final Instant now = Instant.parse("2026-12-21T00:00:00Z");

	@Mock
	private AccountRepository accounts;
	@Mock
	private AccountService accountService;
	private NotificationPreferencesService service;

	@BeforeEach
	void setUp() {
		service = new NotificationPreferencesService(accounts, accountService, Clock.fixed(now, ZoneOffset.UTC));
	}

	@Test
	void defaultsToEnabledForEveryCategory() {
		when(accountService.getCurrent(accountId)).thenReturn(account);
		var result = service.get(accountId);
		assertThat(result.version()).isZero();
		assertThat(result.updatedAt()).isNull();
		assertThat(result.categories()).hasSize(10).allSatisfy(item -> {
			assertThat(item.email()).isTrue();
			assertThat(item.push()).isTrue();
		});
	}

	@Test
	void savesAndReloadsByCategoryRegardlessOfInputOrder() {
		when(accounts.findForUpdateById(accountId)).thenReturn(Optional.of(account));
		when(accounts.saveAndFlush(account)).thenReturn(account);
		var input = Arrays.stream(NotificationCategory.values())
			.map(category -> new NotificationChannelPreference(category, category != NotificationCategory.TASK, true))
			.toList().reversed();
		var saved = service.update(accountId, new UpdateNotificationPreferencesRequest(input, 0L));
		assertThat(saved.version()).isEqualTo(1);
		assertThat(saved.updatedAt()).isEqualTo(now);
		assertThat(saved.categories()).contains(new NotificationChannelPreference(NotificationCategory.TASK, false, true));
		when(accountService.getCurrent(accountId)).thenReturn(account);
		assertThat(service.get(accountId)).isEqualTo(saved);
	}

	@Test
	void rejectsStaleVersionBeforeChangingAccount() {
		when(accounts.findForUpdateById(accountId)).thenReturn(Optional.of(account));
		assertThatThrownBy(() -> service.update(accountId, new UpdateNotificationPreferencesRequest(List.of(), 1L)))
			.isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);
		verify(accounts, never()).saveAndFlush(any());
	}

	@Test
	void rejectsDuplicateOrMissingCategory() {
		when(accounts.findForUpdateById(accountId)).thenReturn(Optional.of(account));
		var duplicate = java.util.Collections.nCopies(10,
			new NotificationChannelPreference(NotificationCategory.TASK, true, true));
		assertThatThrownBy(() -> service.update(accountId, new UpdateNotificationPreferencesRequest(duplicate, 0L)))
			.isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);
		verify(accounts, never()).saveAndFlush(any());
	}
}
