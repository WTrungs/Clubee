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
import com.clubee.server.modules.account.dto.EmailChangeRequest;
import com.clubee.server.modules.account.dto.ProfileResponse;
import com.clubee.server.modules.account.dto.UpdateProfileRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

	private static final Duration LIFETIME = Duration.ofHours(24);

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

	private ProfileService service;

	private Account account;

	@BeforeEach
	void setUp() {
		AccountService accountService = new AccountService(accountRepository, passwordEncoder, emailVerificationService);
		service = new ProfileService(accountRepository, accountService, tokenService, mails,
			Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), ZoneOffset.UTC),
			new VerificationProperties(LIFETIME, Duration.ofMinutes(15)));
		account = Account.register("an@example.com", "Nguyễn An", passwordEncoder.encode("matkhau123"));
		account.activate();
		ReflectionTestUtils.setField(account, "id", accountId);
		when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
	}

	@Test
	void updateSavesFieldsAndRaisesProfileVersion() {
		when(accountRepository.saveAndFlush(any())).thenReturn(account);

		ProfileResponse profile = service.update(accountId,
			new UpdateProfileRequest("Nguyễn Văn An", "0912345678", "2004-05-20", "23520002", "f-cs", "KHMT2023.1", 0L));

		assertThat(profile.fullName()).isEqualTo("Nguyễn Văn An");
		assertThat(profile.birthDate()).isEqualTo(LocalDate.of(2004, 5, 20));
		assertThat(profile.version()).isEqualTo(1);
		assertThat(profile.accountType()).isEqualTo("USER");
		assertThat(profile.studentInfo().facultyName()).isEqualTo("Khoa học máy tính");
	}

	@Test
	void updateReportsBirthDateAndStudentErrorsTogether() {
		assertThatThrownBy(() -> service.update(accountId,
			new UpdateProfileRequest("Nguyễn An", null, "2005-02-30", null, "f-cs", "KTPM2023.1", 0L)))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(ex.getFieldErrorKeys()).containsOnlyKeys("birthDate", "studentId", "className");
			});
		verify(accountRepository, never()).saveAndFlush(any());
	}

	@Test
	void updateRejectsStudentIdOfAnotherAccount() {
		when(accountRepository.existsByStudentIdIgnoreCaseAndIdNot("23520002", accountId)).thenReturn(true);

		assertError(() -> service.update(accountId,
			new UpdateProfileRequest("Nguyễn An", null, null, "23520002", "f-cs", "KHMT2023.1", 0L)),
			ErrorCode.STUDENT_ID_TAKEN);
	}

	@Test
	void updateMapsStudentIdRaceToConflict() {
		when(accountRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException(
			"duplicate key value violates unique constraint \"account_student_id_ux\""));

		assertError(() -> service.update(accountId,
			new UpdateProfileRequest("Nguyễn An", null, null, "23520002", "f-cs", "KHMT2023.1", 0L)),
			ErrorCode.STUDENT_ID_TAKEN);
	}

	@Test
	void administratorHasNoStudentFields() {
		account.grantAdmin();
		when(accountRepository.saveAndFlush(any())).thenReturn(account);

		ProfileResponse profile = service.update(accountId,
			new UpdateProfileRequest("Quản trị", null, null, "23520002", "f-cs", "KHMT2023.1", 0L));

		assertThat(profile.accountType()).isEqualTo("ADMIN");
		assertThat(profile.studentInfo()).isNull();
	}

	@Test
	void updateRejectsStaleVersion() {
		assertError(() -> service.update(accountId, new UpdateProfileRequest("Nguyễn An", null, null, null, null, null, 3L)),
			ErrorCode.VERSION_CONFLICT);
		verify(accountRepository, never()).saveAndFlush(any());
	}

	@ParameterizedTest
	@ValueSource(strings = {"1899-12-31", "2026-12-08", "2005-02-30", "hom-qua"})
	void updateRejectsImpossibleBirthDate(String birthDate) {
		assertError(() -> service.update(accountId, new UpdateProfileRequest("Nguyễn An", null, birthDate, "23520002", "f-cs",
			"KHMT2023.1", 0L)),
			ErrorCode.VALIDATION);
	}

	@Test
	void emailChangeRejectsWrongPasswordWithoutSendingMail() {
		assertError(() -> service.requestEmailChange(accountId, new EmailChangeRequest("moi@example.com", "sai")),
			ErrorCode.WRONG_PASSWORD);
		verifyNoInteractions(tokenService, mails);
	}

	@Test
	void emailChangeRejectsAddressOfAnotherAccount() {
		when(accountRepository.existsByEmailIgnoreCase("moi@example.com")).thenReturn(true);

		assertError(() -> service.requestEmailChange(accountId, new EmailChangeRequest("moi@example.com", "matkhau123")),
			ErrorCode.EMAIL_TAKEN);
		verifyNoInteractions(tokenService, mails);
	}

	@Test
	void emailChangeMailsTheNewAddressAndKeepsTheOldOne() {
		when(tokenService.issue(accountId, TokenPurpose.CHANGE_EMAIL, "moi@example.com", LIFETIME)).thenReturn("raw");

		service.requestEmailChange(accountId, new EmailChangeRequest(" Moi@example.com ", "matkhau123"));

		verify(mails).emailChange("moi@example.com", "Nguyễn An", "raw", LIFETIME);
		assertThat(account.getEmail()).isEqualTo("an@example.com");
		assertThat(account.getProfileVersion()).isEqualTo(1);
	}

	@Test
	void emailChangeIsRefusedDuringCooldown() {
		when(tokenService.issuedWithin(accountId, TokenPurpose.CHANGE_EMAIL, AccountTokenService.MAIL_COOLDOWN))
			.thenReturn(true);

		assertError(() -> service.requestEmailChange(accountId, new EmailChangeRequest("moi@example.com", "matkhau123")),
			ErrorCode.TOO_MANY_REQUESTS);
		verify(tokenService, never()).issue(any(), any(), any(), any());
		verifyNoInteractions(mails);
	}

	private static void assertError(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

}
