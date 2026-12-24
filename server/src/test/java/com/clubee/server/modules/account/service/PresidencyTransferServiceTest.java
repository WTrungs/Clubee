package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.api.ClubGovernance;
import com.clubee.server.modules.account.api.PresidencyMemberships;
import com.clubee.server.modules.account.api.PresidencyNotice;
import com.clubee.server.modules.account.api.PresidencyClubAccess;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.account.repository.PresidencyTransferRequestRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PresidencyTransferServiceTest {
	private static final Instant NOW = Instant.parse("2026-12-24T00:00:00Z");
	private final UUID clubId = UUID.randomUUID();
	private final UUID accountId = UUID.randomUUID();
	private final CurrentUser user = new CurrentUser(accountId, "USER");
	@Mock private PresidencyTransferRequestRepository requests;
	@Mock private AccountRepository accounts;
	@Mock private PresidencyMemberships memberships;
	@Mock private PresidencyNotice notices;
	@Mock private ClubGovernance governance;
	@Mock private ClubMutationLock locks;
	@Mock private Account account;
	@Mock private PresidencyClubAccess clubs;
	private PresidencyTransferService service;

	@BeforeEach
	void setUp() {
		service = new PresidencyTransferService(requests, accounts, memberships, notices, governance, locks,
			Clock.fixed(NOW, ZoneOffset.UTC), clubs);
	}

	@Test
	void rejectsNonMember() {
		assertError(() -> service.create(user, clubId, "Lý do hợp lệ"), ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
	}

	@Test
	void rejectsEmptyHolderGroup() {
		when(memberships.isOfficial(clubId, accountId)).thenReturn(true);
		when(governance.findHolders(clubId)).thenReturn(new ClubGovernance.State(ClubGovernance.Status.RESOLVED, UUID.randomUUID(), List.of(), null));
		assertError(() -> service.create(user, clubId, "Lý do hợp lệ"), ErrorCode.ORG_DATA_INCONSISTENT);
	}

	@Test
	void rejectsExactlyThirtyDays() {
		givenHolder();
		when(account.getLastLoginAt()).thenReturn(NOW.minusSeconds(30L * 86400));
		assertError(() -> service.create(user, clubId, "Lý do hợp lệ"), ErrorCode.PRESIDENCY_TRANSFER_TOO_EARLY);
	}

	@Test
	void acceptsAccountCreatedMoreThanThirtyDaysAgoWhenNeverLoggedIn() {
		givenHolder();
		when(account.getCreatedAt()).thenReturn(NOW.minusSeconds(30L * 86400 + 1));
		when(requests.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		service.create(user, clubId, "Lý do hợp lệ");
		verify(requests).saveAndFlush(any());
	}

	private void givenHolder() {
		when(memberships.isOfficial(clubId, accountId)).thenReturn(true);
		when(governance.findHolders(clubId)).thenReturn(new ClubGovernance.State(ClubGovernance.Status.RESOLVED,
			UUID.randomUUID(), List.of(new ClubGovernance.Holder(accountId, Set.of(UUID.randomUUID()))), null));
		when(accounts.findForUpdateById(accountId)).thenReturn(Optional.of(account));
	}

	@Test
	void refusesMissingAccountAndUnresolvedGovernance() {
		when(memberships.isOfficial(clubId, accountId)).thenReturn(true);
		when(governance.findHolders(clubId)).thenReturn(new ClubGovernance.State(ClubGovernance.Status.INCONSISTENT_DATA, null, List.of(), null));
		assertError(() -> service.create(user, clubId, "Lý do hợp lệ"), ErrorCode.ORG_DATA_INCONSISTENT);
		when(governance.findHolders(clubId)).thenReturn(new ClubGovernance.State(ClubGovernance.Status.RESOLVED, UUID.randomUUID(), List.of(new ClubGovernance.Holder(accountId, Set.of(UUID.randomUUID()))), null));
		assertError(() -> service.create(user, clubId, "Lý do hợp lệ"), ErrorCode.ORG_DATA_INCONSISTENT);
	}

	private static void assertError(Runnable action, ErrorCode code) {
		assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
			error -> org.assertj.core.api.Assertions.assertThat(error.getErrorCode()).isEqualTo(code));
	}
}
