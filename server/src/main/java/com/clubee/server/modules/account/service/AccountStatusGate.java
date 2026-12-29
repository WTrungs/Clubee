package com.clubee.server.modules.account.service;

import com.clubee.server.common.security.AccountGate;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AccountStatusGate implements AccountGate {

	private final AccountRepository accountRepository;

	@Override
	public boolean isActive(UUID accountId) {
		return accountRepository.existsByIdAndStatus(accountId, AccountStatus.ACTIVE);
	}

}
