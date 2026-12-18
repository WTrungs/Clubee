package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.entity.AccountToken;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccountTokenServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");

	@Mock
	private AccountTokenRepository repository;

	@Test
	void pendingEmailIgnoresExpiredLink() {
		UUID accountId = UUID.randomUUID();
		when(repository.findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(accountId, TokenPurpose.CHANGE_EMAIL))
			.thenReturn(List.of(AccountToken.issue(accountId, TokenPurpose.CHANGE_EMAIL, "hash", "moi@example.com", NOW)));
		AccountTokenService service = new AccountTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

		assertThat(service.pendingEmail(accountId)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({"59, true", "60, false"})
	void issuedWithinLooksAtTheAgeOfOpenTokens(long ageSeconds, boolean expected) {
		UUID accountId = UUID.randomUUID();
		AccountToken token = AccountToken.issue(accountId, TokenPurpose.RESET_PASSWORD, "hash", null, null);
		ReflectionTestUtils.setField(token, "createdAt", NOW.minusSeconds(ageSeconds));
		when(repository.findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(accountId, TokenPurpose.RESET_PASSWORD))
			.thenReturn(List.of(token));
		AccountTokenService service = new AccountTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

		assertThat(service.issuedWithin(accountId, TokenPurpose.RESET_PASSWORD, AccountTokenService.MAIL_COOLDOWN))
			.isEqualTo(expected);
	}

	@Test
	void issueStoresOnlyTheHashAndRevokesOpenTokensOfTheSamePurpose() {
		UUID accountId = UUID.randomUUID();
		AccountToken previous = AccountToken.issue(accountId, TokenPurpose.RESET_PASSWORD, "old", null, null);
		when(repository.findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(accountId, TokenPurpose.RESET_PASSWORD))
			.thenReturn(List.of(previous));
		AccountTokenService service = new AccountTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

		String raw = service.issue(accountId, TokenPurpose.RESET_PASSWORD, null, Duration.ofMinutes(30));

		ArgumentCaptor<AccountToken> saved = ArgumentCaptor.forClass(AccountToken.class);
		verify(repository).save(saved.capture());
		assertThat(saved.getValue().getTokenHash()).isEqualTo(AccountTokenService.hash(raw)).hasSize(64).isNotEqualTo(raw);
		assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
		assertThat(previous.getRevokedAt()).isEqualTo(NOW);
	}

}
