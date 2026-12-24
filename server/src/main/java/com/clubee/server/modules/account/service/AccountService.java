package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.RegisterRequest;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

	private static final int BCRYPT_MAX_BYTES = 72;

	static final String EMAIL_UNIQUE_INDEX = "account_email_ux";

	private final AccountRepository accountRepository;

	private final PasswordEncoder passwordEncoder;

	private final EmailVerificationService emailVerificationService;

	private final String unknownAccountHash;

	public AccountService(AccountRepository accountRepository, PasswordEncoder passwordEncoder,
			EmailVerificationService emailVerificationService) {
		this.emailVerificationService = emailVerificationService;
		this.accountRepository = accountRepository;
		this.passwordEncoder = passwordEncoder;
		this.unknownAccountHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	@Transactional
	public Account register(RegisterRequest request) {
		String email = normalizeEmail(request.email());
		if (accountRepository.existsByEmailIgnoreCase(email)) {
			throw emailTaken();
		}
		Account account = Account.register(email, request.fullName().trim(), passwordEncoder.encode(request.password()));
		try {
			account = accountRepository.saveAndFlush(account);
		}
		catch (DataIntegrityViolationException ex) {
			if (ex.getMessage() != null && ex.getMessage().contains(EMAIL_UNIQUE_INDEX)) {
				throw emailTaken();
			}
			throw ex;
		}
		emailVerificationService.start(account);
		return account;
	}

	@Transactional
	public Account authenticate(String email, String password) {
		Optional<Account> found = accountRepository.findForUpdateByEmailIgnoreCase(normalizeEmail(email));
		boolean passwordMatches = matches(password, found.map(Account::getPasswordHash).orElse(unknownAccountHash));
		if (found.isEmpty() || !passwordMatches) {
			throw new BusinessException(ErrorCode.BAD_CREDENTIALS);
		}
		Account account = found.get();
		if (account.getStatus() == AccountStatus.PENDING_VERIFICATION) {
			throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
		}
		if (account.getStatus() == AccountStatus.LOCKED) {
			throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
		}
		account.recordLogin(Instant.now());
		return account;
	}

	@Transactional(readOnly = true)
	public Account getCurrent(UUID accountId) {
		return accountRepository.findById(accountId)
			.filter(account -> account.getStatus() == AccountStatus.ACTIVE)
			.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
	}

	boolean passwordMatches(Account account, String password) {
		return matches(password, account.getPasswordHash());
	}

	private boolean matches(String password, String passwordHash) {
		String rawPassword = password == null ? "" : password;
		return rawPassword.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES
			&& passwordEncoder.matches(rawPassword, passwordHash);
	}

	private static String normalizeEmail(String email) {
		return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
	}

	private static BusinessException emailTaken() {
		return new BusinessException(ErrorCode.EMAIL_TAKEN).withFieldError("email", "validation.email.taken");
	}

}
