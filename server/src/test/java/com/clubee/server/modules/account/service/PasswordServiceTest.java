package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.ChangePasswordRequest;
import com.clubee.server.modules.account.dto.PasswordResetLinkResponse;
import com.clubee.server.modules.account.entity.Account;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PasswordServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");

	private final UUID accountId = UUID.randomUUID();

	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private AccountTokenService tokenService;

	@Mock
	private AccountMails mails;

	@Mock
	private EmailVerificationService emailVerificationService;

	private PasswordService service;

	@BeforeEach
	void setUp() {
		AccountService accountService = new AccountService(accountRepository, passwordEncoder, emailVerificationService);
		service = new PasswordService(accountRepository, accountService, tokenService, mails, passwordEncoder,
			Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void requestResetMailsActiveAccount() {
		Account account = activeAccount();
		when(accountRepository.findForUpdateByEmailIgnoreCase("an@example.com")).thenReturn(Optional.of(account));
		when(tokenService.issue(accountId, TokenPurpose.RESET_PASSWORD, null, PasswordService.RESET_LIFETIME))
			.thenReturn("raw");

		service.requestReset(" AN@example.com ");

		verify(mails).passwordReset("an@example.com", "Nguyễn An", "raw", PasswordService.RESET_LIFETIME);
	}

	@Test
	void requestResetSendsNothingDuringCooldown() {
		when(accountRepository.findForUpdateByEmailIgnoreCase("an@example.com")).thenReturn(Optional.of(activeAccount()));
		when(tokenService.issuedWithin(accountId, TokenPurpose.RESET_PASSWORD, AccountTokenService.MAIL_COOLDOWN))
			.thenReturn(true);

		service.requestReset("an@example.com");

		verify(tokenService, never()).issue(any(), any(), any(), any());
		verifyNoInteractions(mails);
	}

	@Test
	void requestResetStaysSilentForPendingAccount() {
		when(accountRepository.findForUpdateByEmailIgnoreCase("an@example.com")).thenReturn(Optional.of(account()));

		service.requestReset("an@example.com");

		verifyNoInteractions(tokenService, mails);
	}

	@Test
	void describeResetReportsExpiryAndMasksEmail() {
		givenToken(NOW);
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(activeAccount()));

		PasswordResetLinkResponse link = service.describeReset("raw");

		assertThat(link.status()).isEqualTo(PasswordResetLinkResponse.Status.EXPIRED);
		assertThat(link.emailHint()).isEqualTo("an***@example.com");
	}

	@Test
	void completeResetChangesPasswordAndUsesToken() {
		AccountToken token = givenToken(NOW.plusSeconds(60));
		Account account = activeAccount();
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

		assertThat(service.completeReset("raw", "matkhau456")).isEqualTo(accountId);

		assertThat(passwordEncoder.matches("matkhau456", account.getPasswordHash())).isTrue();
		assertThat(token.getUsedAt()).isEqualTo(NOW);
		verify(tokenService).revokeOpen(accountId, TokenPurpose.RESET_PASSWORD);
		verify(tokenService).revokeOpen(accountId, TokenPurpose.CHANGE_EMAIL);
	}

	@Test
	void completeResetRejectsExpiredLinkBeforeCheckingPassword() {
		givenToken(NOW);

		assertError(() -> service.completeReset("raw", "x"), ErrorCode.RESET_LINK_EXPIRED);
	}

	@Test
	void completeResetReportsLockedAccountAsUnprocessable() {
		givenToken(NOW.plusSeconds(60));
		Account account = activeAccount();
		account.lock();
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

		assertThatThrownBy(() -> service.completeReset("raw", "matkhau456"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_LOCKED);
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
			});
	}

	@Test
	void completeResetRejectsTokenOfAnotherPurpose() {
		AccountToken token = AccountToken.issue(accountId, TokenPurpose.VERIFY_EMAIL, "hash", null, null);
		when(tokenService.find("raw")).thenReturn(Optional.of(token));

		assertError(() -> service.completeReset("raw", "matkhau456"), ErrorCode.RESET_LINK_NOT_FOUND);
	}

	@Test
	void completeResetRejectsUsedLink() {
		givenToken(NOW.plusSeconds(60)).use(NOW);

		assertError(() -> service.completeReset("raw", "matkhau456"), ErrorCode.RESET_LINK_USED);
	}

	@Test
	void completeResetRejectsShortPassword() {
		givenToken(NOW.plusSeconds(60));
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(activeAccount()));

		assertThatThrownBy(() -> service.completeReset("raw", "ngan"))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getFieldErrorKeys()).containsKey("newPassword"));
	}

	@Test
	void changeRejectsWrongCurrentPassword() {
		Account account = activeAccount();
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

		assertError(() -> service.change(accountId, new ChangePasswordRequest("sai-mat-khau", "matkhau456")),
			ErrorCode.WRONG_PASSWORD);
		assertThat(passwordEncoder.matches("matkhau123", account.getPasswordHash())).isTrue();
	}

	@Test
	void changeRejectsSamePassword() {
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(activeAccount()));

		assertError(() -> service.change(accountId, new ChangePasswordRequest("matkhau123", "matkhau123")),
			ErrorCode.VALIDATION);
	}

	@Test
	void changeStoresNewPasswordAndRevokesResetLinks() {
		Account account = activeAccount();
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
		when(accountRepository.saveAndFlush(any())).thenReturn(account);

		service.change(accountId, new ChangePasswordRequest("matkhau123", "matkhau456"));

		assertThat(passwordEncoder.matches("matkhau456", account.getPasswordHash())).isTrue();
		verify(tokenService).revokeOpen(accountId, TokenPurpose.RESET_PASSWORD);
		verify(tokenService).revokeOpen(accountId, TokenPurpose.CHANGE_EMAIL);
	}

	private AccountToken givenToken(Instant expiresAt) {
		AccountToken token = AccountToken.issue(accountId, TokenPurpose.RESET_PASSWORD, "hash", null, expiresAt);
		when(tokenService.find("raw")).thenReturn(Optional.of(token));
		return token;
	}

	private Account account() {
		Account account = Account.register("an@example.com", "Nguyễn An", passwordEncoder.encode("matkhau123"));
		ReflectionTestUtils.setField(account, "id", accountId);
		return account;
	}

	private Account activeAccount() {
		Account account = account();
		account.activate();
		return account;
	}

	private static void assertError(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

}
