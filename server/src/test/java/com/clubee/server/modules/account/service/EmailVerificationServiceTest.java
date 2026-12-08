package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountToken;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");

	private final UUID accountId = UUID.randomUUID();

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private AccountTokenService tokenService;

	@Mock
	private AccountMails mails;

	private EmailVerificationService service;

	@BeforeEach
	void setUp() {
		service = new EmailVerificationService(accountRepository, tokenService, mails, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void startIssuesTokenThatNeverExpiresAndMailsIt() {
		Account account = account();
		when(tokenService.issue(accountId, TokenPurpose.VERIFY_EMAIL, null, null)).thenReturn("raw");

		service.start(account);

		verify(mails).emailVerification("an@example.com", "Nguyễn An", "raw");
	}

	@Test
	void completeActivatesAccountAndUsesToken() {
		Account account = account();
		AccountToken token = token(TokenPurpose.VERIFY_EMAIL);
		when(tokenService.find("raw")).thenReturn(Optional.of(token));
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

		service.complete("raw");

		assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
		assertThat(token.getUsedAt()).isEqualTo(NOW);
	}

	@Test
	void completeChangesEmailAndRevokesResetLinks() {
		Account account = account();
		account.activate();
		when(tokenService.find("raw")).thenReturn(Optional.of(changeToken()));
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

		service.complete("raw");

		assertThat(account.getEmail()).isEqualTo("moi@example.com");
		assertThat(account.getProfileVersion()).isEqualTo(1);
		verify(tokenService).revokeOpen(accountId, TokenPurpose.RESET_PASSWORD);
	}

	@Test
	void completeRejectsEmailTakenMeanwhile() {
		Account account = account();
		account.activate();
		when(tokenService.find("raw")).thenReturn(Optional.of(changeToken()));
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
		when(accountRepository.existsByEmailIgnoreCase("moi@example.com")).thenReturn(true);

		assertError(ErrorCode.EMAIL_TAKEN);
		assertThat(account.getEmail()).isEqualTo("an@example.com");
	}

	@Test
	void completeRejectsEmailChangeOfLockedAccount() {
		Account account = account();
		account.activate();
		account.lock();
		when(tokenService.find("raw")).thenReturn(Optional.of(changeToken()));
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

		assertError(ErrorCode.ACCOUNT_LOCKED);
	}

	@Test
	void completeRejectsUnknownToken() {
		when(tokenService.find("raw")).thenReturn(Optional.empty());

		assertError(ErrorCode.VERIFICATION_LINK_NOT_FOUND);
	}

	@Test
	void completeRejectsTokenOfAnotherPurpose() {
		when(tokenService.find("raw")).thenReturn(Optional.of(token(TokenPurpose.RESET_PASSWORD)));

		assertError(ErrorCode.VERIFICATION_LINK_NOT_FOUND);
	}

	@Test
	void completeRejectsUsedToken() {
		AccountToken token = token(TokenPurpose.VERIFY_EMAIL);
		token.use(NOW);
		when(tokenService.find("raw")).thenReturn(Optional.of(token));

		assertError(ErrorCode.VERIFICATION_LINK_USED);
	}

	private void assertError(ErrorCode expected) {
		assertThatThrownBy(() -> service.complete("raw"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

	private AccountToken changeToken() {
		return AccountToken.issue(accountId, TokenPurpose.CHANGE_EMAIL, "hash", "moi@example.com", null);
	}

	private AccountToken token(TokenPurpose purpose) {
		return AccountToken.issue(accountId, purpose, "hash", null, null);
	}

	private Account account() {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");
		ReflectionTestUtils.setField(account, "id", accountId);
		return account;
	}

}
