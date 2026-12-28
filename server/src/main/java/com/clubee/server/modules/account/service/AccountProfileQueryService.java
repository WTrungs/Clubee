package com.clubee.server.modules.account.service;

import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.AccountProfileQuery;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AccountProfileQueryService implements AccountProfileQuery {

	private final AccountRepository accounts;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, AccountProfile> profilesOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		return accounts.findByIdIn(accountIds).stream()
			.collect(Collectors.toMap(Account::getId, AccountProfileQueryService::toProfile));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UUID> findIdByEmail(String email) {
		return accounts.findByEmailIgnoreCase(email).map(Account::getId);
	}

	private static AccountProfile toProfile(Account account) {
		return new AccountProfile(account.getId(), account.getFullName(), account.getEmail(), account.getPhone(),
			account.studentInfo());
	}

}
