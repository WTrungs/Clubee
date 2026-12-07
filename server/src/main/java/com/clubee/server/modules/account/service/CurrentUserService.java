package com.clubee.server.modules.account.service;

import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.account.dto.CurrentUserResponse;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountType;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

	private final AccountService accountService;

	private final ObjectProvider<ClubMembershipSummaryProvider> membershipProvider;

	public CurrentUserService(AccountService accountService,
		ObjectProvider<ClubMembershipSummaryProvider> membershipProvider) {
		this.accountService = accountService;
		this.membershipProvider = membershipProvider;
	}

	public CurrentUserResponse current(UUID accountId) {
		return describe(accountService.getCurrent(accountId));
	}

	public CurrentUserResponse describe(Account account) {
		return CurrentUserResponse.from(account, membershipsOf(account));
	}

	private List<ClubMembershipSummary> membershipsOf(Account account) {
		if (account.getAccountType() == AccountType.ADMIN) {
			return List.of();
		}
		ClubMembershipSummaryProvider provider = membershipProvider.getIfAvailable();
		return provider == null ? List.of() : provider.membershipsOf(account.getId());
	}

}
