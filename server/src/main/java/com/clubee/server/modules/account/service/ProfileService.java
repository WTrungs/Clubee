package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.EmailChangeReceipt;
import com.clubee.server.modules.account.dto.EmailChangeRequest;
import com.clubee.server.modules.account.dto.ProfileResponse;
import com.clubee.server.modules.account.dto.UpdateProfileRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

	private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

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
		account.updateProfile(request.fullName(), request.phone(), parseBirthDate(request.birthDate()));
		return describe(accountRepository.saveAndFlush(account));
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

	private LocalDate parseBirthDate(String value) {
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
			throw invalidBirthDate();
		}
		throw invalidBirthDate();
	}

	private static BusinessException invalidBirthDate() {
		return new BusinessException(ErrorCode.VALIDATION)
			.withFieldError("birthDate", "validation.profile.birthDate.invalid");
	}

}
