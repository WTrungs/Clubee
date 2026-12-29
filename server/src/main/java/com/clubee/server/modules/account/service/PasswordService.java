package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.ChangePasswordRequest;
import com.clubee.server.modules.account.dto.PasswordResetLinkResponse;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountToken;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordService {

	static final Duration RESET_LIFETIME = Duration.ofMinutes(30);

	private static final int MIN_LENGTH = 8;

	private static final int MAX_LENGTH = 72;

	private final AccountRepository accountRepository;

	private final AccountService accountService;

	private final AccountTokenService tokenService;

	private final AccountMails mails;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	@Transactional
	public void requestResetForAdmin(Account account) {
		String token = tokenService.issue(account.getId(), TokenPurpose.RESET_PASSWORD, null, RESET_LIFETIME);
		mails.passwordReset(account.getEmail(), account.getFullName(), token, RESET_LIFETIME);
	}

	@Transactional
	public void requestReset(String email) {
		String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
		accountRepository.findForUpdateByEmailIgnoreCase(normalized)
			.filter(account -> account.getStatus() == AccountStatus.ACTIVE)
			.filter(account -> !tokenService.issuedWithin(
				account.getId(), TokenPurpose.RESET_PASSWORD, AccountTokenService.MAIL_COOLDOWN))
			.ifPresent(account -> {
				String token = tokenService.issue(account.getId(), TokenPurpose.RESET_PASSWORD, null, RESET_LIFETIME);
				mails.passwordReset(account.getEmail(), account.getFullName(), token, RESET_LIFETIME);
			});
	}

	@Transactional(readOnly = true)
	public PasswordResetLinkResponse describeReset(String rawToken) {
		AccountToken token = resetToken(rawToken);
		Account account = accountRepository.findById(token.getAccountId()).orElseThrow();
		return new PasswordResetLinkResponse(statusOf(token), mask(account.getEmail()), token.getExpiresAt());
	}

	@Transactional
	public UUID completeReset(String rawToken, String newPassword) {
		AccountToken token = resetToken(rawToken);
		switch (statusOf(token)) {
			case USED -> throw new BusinessException(ErrorCode.RESET_LINK_USED);
			case EXPIRED -> throw new BusinessException(ErrorCode.RESET_LINK_EXPIRED);
			case VALID -> {
			}
		}
		Account account = accountRepository.findById(token.getAccountId()).orElseThrow();
		if (account.getStatus() == AccountStatus.LOCKED) {
			throw new BusinessException(ErrorCode.ACCOUNT_LOCKED)
				.withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
				.withDetail("error.account.resetLocked");
		}
		requireValidPassword(newPassword);
		account.changePassword(passwordEncoder.encode(newPassword));
		token.use(clock.instant());
		tokenService.revokeOpen(account.getId(), TokenPurpose.RESET_PASSWORD);
		tokenService.revokeOpen(account.getId(), TokenPurpose.CHANGE_EMAIL);
		return account.getId();
	}

	@Transactional
	public void change(UUID accountId, ChangePasswordRequest request) {
		Account account = accountService.getCurrent(accountId);
		if (!accountService.passwordMatches(account, request.currentPassword())) {
			throw new BusinessException(ErrorCode.WRONG_PASSWORD)
				.withFieldError("currentPassword", "error.WRONG_PASSWORD");
		}
		if (request.newPassword().equals(request.currentPassword())) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withFieldError("newPassword", "validation.password.unchanged");
		}
		account.changePassword(passwordEncoder.encode(request.newPassword()));
		tokenService.revokeOpen(accountId, TokenPurpose.RESET_PASSWORD);
		tokenService.revokeOpen(accountId, TokenPurpose.CHANGE_EMAIL);
		accountRepository.saveAndFlush(account);
	}

	private AccountToken resetToken(String rawToken) {
		return tokenService.find(rawToken)
			.filter(found -> found.getPurpose() == TokenPurpose.RESET_PASSWORD)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESET_LINK_NOT_FOUND));
	}

	private PasswordResetLinkResponse.Status statusOf(AccountToken token) {
		if (!token.isOpen()) {
			return PasswordResetLinkResponse.Status.USED;
		}
		return token.isExpired(clock.instant())
			? PasswordResetLinkResponse.Status.EXPIRED
			: PasswordResetLinkResponse.Status.VALID;
	}

	private static void requireValidPassword(String password) {
		String problem = null;
		if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
			problem = "validation.password.size";
		}
		else if (password.getBytes(StandardCharsets.UTF_8).length > MAX_LENGTH) {
			problem = "validation.password.maxBytes";
		}
		if (problem != null) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("newPassword", problem);
		}
	}

	private static String mask(String email) {
		int at = email.indexOf('@');
		return email.substring(0, Math.min(2, at)) + "***" + email.substring(at);
	}

}
