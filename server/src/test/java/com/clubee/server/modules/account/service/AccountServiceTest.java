package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.account.dto.RegisterRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

	private static final String PASSWORD = "matkhau123";

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private EmailVerificationService emailVerificationService;

	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

	private AccountService accountService;

	@BeforeEach
	void setUp() {
		accountService = new AccountService(accountRepository, passwordEncoder, emailVerificationService);
	}

	@Test
	void registerNormalizesEmailAndCreatesPendingAccount() {
		when(accountRepository.existsByEmailIgnoreCase("an@example.com")).thenReturn(false);
		when(accountRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

		Account account = accountService.register(new RegisterRequest("  Nguyễn An ", " An@Example.COM ", PASSWORD,
			" 23520001 ", "f-se", "KTPM2023.1"));

		assertThat(account.getEmail()).isEqualTo("an@example.com");
		assertThat(account.getFullName()).isEqualTo("Nguyễn An");
		assertThat(account.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
		assertThat(account.studentInfo())
			.isEqualTo(new StudentInfo("23520001", "f-se", "Công nghệ phần mềm", "KTPM2023.1"));
		assertThat(passwordEncoder.matches(PASSWORD, account.getPasswordHash())).isTrue();
		verify(emailVerificationService).start(account);
	}

	@Test
	void registerRejectsTakenEmailWithFieldError() {
		when(accountRepository.existsByEmailIgnoreCase("an@example.com")).thenReturn(true);

		assertThatThrownBy(() -> accountService.register(new RegisterRequest("Nguyễn An", "an@example.com", PASSWORD,
			"23520001", "f-se", "KTPM2023.1")))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.EMAIL_TAKEN);
				assertThat(ex.getFieldErrorKeys()).containsKey("email");
			});
		verify(accountRepository, never()).saveAndFlush(any());
	}

	@Test
	void registerRejectsTakenStudentId() {
		when(accountRepository.existsByStudentIdIgnoreCase("23520001")).thenReturn(true);

		assertThatThrownBy(() -> accountService.register(new RegisterRequest("Nguyễn An", "an@example.com", PASSWORD,
			"23520001", "f-se", "KTPM2023.1")))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.STUDENT_ID_TAKEN);
				assertThat(ex.getFieldErrorKeys()).containsKey("studentId");
			});
		verify(accountRepository, never()).saveAndFlush(any());
	}

	@Test
	void registerReportsTheEmailFirstWhenTheSameFormIsSentTwice() {
		when(accountRepository.existsByEmailIgnoreCase("an@example.com")).thenReturn(false, true);
		when(accountRepository.existsByStudentIdIgnoreCase("23520001")).thenReturn(true);

		assertError(() -> accountService.register(new RegisterRequest("Nguyễn An", "an@example.com", PASSWORD,
			"23520001", "f-se", "KTPM2023.1")), ErrorCode.EMAIL_TAKEN);
	}

	@Test
	void registerMapsStudentIdRaceToConflict() {
		when(accountRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException(
			"duplicate key value violates unique constraint \"account_student_id_ux\""));

		assertError(() -> accountService.register(new RegisterRequest("Nguyễn An", "an@example.com", PASSWORD,
			"23520001", "f-se", "KTPM2023.1")), ErrorCode.STUDENT_ID_TAKEN);
	}

	@Test
	void authenticateRejectsUnknownEmail() {
		when(accountRepository.findForUpdateByEmailIgnoreCase("an@example.com")).thenReturn(Optional.empty());

		assertError(() -> accountService.authenticate("an@example.com", PASSWORD), ErrorCode.BAD_CREDENTIALS);
	}

	@Test
	void authenticateRejectsWrongPassword() {
		givenAccount(AccountStatus.ACTIVE);

		assertError(() -> accountService.authenticate("an@example.com", "saimatkhau"), ErrorCode.BAD_CREDENTIALS);
	}

	@Test
	void authenticateRejectsPasswordLongerThanBcryptLimit() {
		givenAccount(AccountStatus.ACTIVE);

		assertError(() -> accountService.authenticate("an@example.com", "ắ".repeat(30)), ErrorCode.BAD_CREDENTIALS);
	}

	@Test
	void authenticateRejectsPendingAccount() {
		givenAccount(AccountStatus.PENDING_VERIFICATION);

		assertError(() -> accountService.authenticate("an@example.com", PASSWORD), ErrorCode.EMAIL_NOT_VERIFIED);
	}

	@Test
	void authenticateRejectsLockedAccount() {
		givenAccount(AccountStatus.LOCKED);

		assertError(() -> accountService.authenticate("an@example.com", PASSWORD), ErrorCode.ACCOUNT_LOCKED);
	}

	@Test
	void authenticateActiveAccountRecordsLogin() {
		Account account = givenAccount(AccountStatus.ACTIVE);

		Account result = accountService.authenticate(" AN@example.com ", PASSWORD);

		assertThat(result).isSameAs(account);
		assertThat(result.getLastLoginAt()).isNotNull();
	}

	private Account givenAccount(AccountStatus status) {
		Account account = Account.register("an@example.com", "Nguyễn An", passwordEncoder.encode(PASSWORD));
		ReflectionTestUtils.setField(account, "status", status);
		when(accountRepository.findForUpdateByEmailIgnoreCase("an@example.com")).thenReturn(Optional.of(account));
		return account;
	}

	private static void assertError(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

}
