package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountToken;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

	private final AccountRepository accountRepository;

	private final AccountTokenService tokenService;

	private final AccountMails mails;

	private final Clock clock;

	@Transactional
	public void start(Account account) {
		String token = tokenService.issue(account.getId(), TokenPurpose.VERIFY_EMAIL, null, null);
		mails.emailVerification(account.getEmail(), account.getFullName(), token);
	}

	@Transactional
	public void complete(String rawToken) {
		AccountToken token = tokenService.find(rawToken)
			.filter(found -> found.getPurpose() != TokenPurpose.RESET_PASSWORD)
			.orElseThrow(() -> new BusinessException(ErrorCode.VERIFICATION_LINK_NOT_FOUND));
		if (!token.isOpen()) {
			throw new BusinessException(ErrorCode.VERIFICATION_LINK_USED);
		}
		Account account = accountRepository.findById(token.getAccountId()).orElseThrow();
		token.use(clock.instant());
		if (token.getPurpose() == TokenPurpose.VERIFY_EMAIL) {
			account.activate();
		}
		else {
			applyEmailChange(account, token.getNewEmail());
		}
	}

	private void applyEmailChange(Account account, String newEmail) {
		if (account.getStatus() == AccountStatus.LOCKED) {
			throw new BusinessException(ErrorCode.ACCOUNT_LOCKED).withStatus(HttpStatus.UNPROCESSABLE_CONTENT);
		}
		if (accountRepository.existsByEmailIgnoreCase(newEmail)) {
			throw emailOwned();
		}
		account.changeEmail(newEmail);
		try {
			accountRepository.saveAndFlush(account);
		}
		catch (DataIntegrityViolationException ex) {
			if (ex.getMessage() != null && ex.getMessage().contains(AccountService.EMAIL_UNIQUE_INDEX)) {
				throw emailOwned();
			}
			throw ex;
		}
		tokenService.revokeOpen(account.getId(), TokenPurpose.RESET_PASSWORD);
	}

	private static BusinessException emailOwned() {
		return new BusinessException(ErrorCode.EMAIL_TAKEN).withDetail("error.account.emailOwned");
	}

}
