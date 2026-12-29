package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.account.dto.EmailChangeReceipt;
import com.clubee.server.modules.account.dto.EmailChangeRequest;
import com.clubee.server.modules.account.dto.ProfileResponse;
import com.clubee.server.modules.account.dto.UpdateProfileRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.account.school.StudentDetails;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

	private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

	private static final String INVALID_BIRTH_DATE = "validation.profile.birthDate.invalid";

	private final AccountRepository accountRepository;

	private final AccountService accountService;

	private final AccountTokenService tokenService;

	private final AccountMails mails;

	private final Clock clock;

	private final VerificationProperties verification;

	@Transactional(readOnly = true)
	public ProfileResponse get(UUID accountId) {
		return describe(accountService.getCurrent(accountId));
	}

	@Transactional
	public ProfileResponse update(UUID accountId, UpdateProfileRequest request) {
		Account account = accountService.getCurrent(accountId);
		if (request.version() == null || request.version() != account.getProfileVersion()) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.account.version.profile");
		}
		FieldErrors errors = new FieldErrors();
		LocalDate birthDate = parseBirthDate(request.birthDate(), errors);
		StudentDetails student = account.getAccountType() == AccountType.USER ? request.student() : null;
		if (student != null) {
			student.errors().forEach(errors::add);
		}
		errors.throwIfAny();
		if (student != null) {
			if (accountRepository.existsByStudentIdIgnoreCaseAndIdNot(student.studentId(), accountId)) {
				throw AccountService.studentIdTaken();
			}
			account.updateStudent(student);
		}
		account.updateProfile(request.fullName(), request.phone(), birthDate);
		try {
			return describe(accountRepository.saveAndFlush(account));
		}
		catch (DataIntegrityViolationException ex) {
			if (AccountService.violates(ex, AccountService.STUDENT_ID_UNIQUE_INDEX)) {
				throw AccountService.studentIdTaken();
			}
			throw ex;
		}
	}

	@Transactional
	public EmailChangeReceipt requestEmailChange(UUID accountId, EmailChangeRequest request) {
		Account account = accountService.getCurrent(accountId);
		String newEmail = request.newEmail();
		if (newEmail.equalsIgnoreCase(account.getEmail())) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withFieldError("newEmail", "validation.email.unchanged");
		}
		if (!accountService.passwordMatches(account, request.currentPassword())) {
			throw new BusinessException(ErrorCode.WRONG_PASSWORD)
				.withFieldError("currentPassword", "error.WRONG_PASSWORD");
		}
		if (accountRepository.existsByEmailIgnoreCase(newEmail)) {
			throw new BusinessException(ErrorCode.EMAIL_TAKEN)
				.withDetail("error.account.emailOwned")
				.withFieldError("newEmail", "validation.email.owned");
		}
		if (tokenService.issuedWithin(accountId, TokenPurpose.CHANGE_EMAIL, AccountTokenService.MAIL_COOLDOWN)) {
			throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS).withDetail("error.account.emailChangeCooldown");
		}
		String token = tokenService.issue(accountId, TokenPurpose.CHANGE_EMAIL, newEmail, verification.linkLifetime());
		mails.emailChange(newEmail, account.getFullName(), token, verification.linkLifetime());
		account.touchProfile();
		accountRepository.saveAndFlush(account);
		return new EmailChangeReceipt(newEmail);
	}

	private ProfileResponse describe(Account account) {
		return ProfileResponse.from(account, tokenService.pendingEmail(account.getId()).orElse(null));
	}

	private LocalDate parseBirthDate(String value, FieldErrors errors) {
		if (value == null) {
			return null;
		}
		try {
			LocalDate date = LocalDate.parse(value);
			if (!date.isBefore(EARLIEST_BIRTH_DATE) && date.isBefore(LocalDate.now(clock))) {
				return date;
			}
		}
		catch (DateTimeParseException ex) {
			errors.add("birthDate", INVALID_BIRTH_DATE);
			return null;
		}
		errors.add("birthDate", INVALID_BIRTH_DATE);
		return null;
	}

}
