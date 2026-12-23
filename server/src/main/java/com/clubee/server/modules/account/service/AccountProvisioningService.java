package com.clubee.server.modules.account.service;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountProvisioningService implements AccountProvisioning {

	private final AccountRepository accountRepository;

	private final PasswordEncoder passwordEncoder;

	AccountProvisioningService(AccountRepository accountRepository, PasswordEncoder passwordEncoder) {
		this.accountRepository = accountRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public boolean createIfMissing(NewAccount newAccount) {
		String email = normalize(newAccount.email());
		if (accountRepository.existsByEmailIgnoreCase(email)) {
			return false;
		}
		Account account = Account.register(email, newAccount.fullName().trim(),
			passwordEncoder.encode(newAccount.rawPassword()));
		switch (newAccount.kind()) {
			case ACTIVE_USER -> account.activate();
			case ADMIN -> {
				account.activate();
				account.grantAdmin();
			}
			case LOCKED_USER -> {
				account.activate();
				account.lock();
			}
			case UNVERIFIED_USER -> {
			}
		}
		if (newAccount.phone() != null || newAccount.birthDate() != null) {
			account.updateProfile(newAccount.fullName().trim(), newAccount.phone(), newAccount.birthDate());
		}
		if (newAccount.lastLoginAt() != null) {
			account.recordLogin(newAccount.lastLoginAt());
		}
		accountRepository.saveAndFlush(account);
		return true;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UUID> findIdByEmail(String email) {
		return accountRepository.findByEmailIgnoreCase(normalize(email)).map(Account::getId);
	}

	private static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

}
