package com.clubee.server.modules.account.service;

import com.clubee.server.modules.account.api.AccountContact;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountDirectoryService implements AccountDirectory {

	private final AccountRepository accountRepository;

	AccountDirectoryService(AccountRepository accountRepository) {
		this.accountRepository = accountRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, PersonName> namesOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, PersonName> names = new HashMap<>();
		for (Account account : accountRepository.findByIdIn(accountIds)) {
			names.put(account.getId(), new PersonName(account.getId(), account.getFullName()));
		}
		return Map.copyOf(names);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isActiveAdministrator(UUID accountId) {
		return accountRepository.findById(accountId)
			.filter(account -> account.getStatus() == AccountStatus.ACTIVE && account.getAccountType() == AccountType.ADMIN).isPresent();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<com.clubee.server.modules.account.api.AccountProfile> profileOf(UUID accountId) {
		return accountRepository.findById(accountId).map(account -> new com.clubee.server.modules.account.api.AccountProfile(account.getId(), account.getFullName(), account.getEmail(), account.getPhone(), account.studentInfo()));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UUID> findActiveUserIdByEmail(String email) {
		if (email == null || email.isBlank()) {
			return Optional.empty();
		}
		return accountRepository.findByEmailIgnoreCase(email.strip())
			.filter(a -> a.getStatus() == AccountStatus.ACTIVE && a.getAccountType() == AccountType.USER)
			.map(Account::getId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, AccountContact> activeContactsOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, AccountContact> contacts = new HashMap<>();
		for (Account account : accountRepository.findByIdIn(accountIds)) {
			if (account.getStatus() == AccountStatus.ACTIVE) {
				contacts.put(account.getId(), new AccountContact(account.getId(), account.getFullName(), account.getEmail()));
			}
		}
		return Map.copyOf(contacts);
	}

}
