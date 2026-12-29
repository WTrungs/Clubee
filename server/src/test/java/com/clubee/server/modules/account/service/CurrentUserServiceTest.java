package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.account.api.StaffEventProvider;
import com.clubee.server.modules.account.api.StaffEventSummary;
import com.clubee.server.modules.account.dto.CurrentUserResponse;
import com.clubee.server.modules.account.entity.Account;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {

	@Mock
	private AccountService accountService;

	@Mock
	private ObjectProvider<ClubMembershipSummaryProvider> membershipProvider;

	@Mock
	private ClubMembershipSummaryProvider provider;

	@Mock
	private ObjectProvider<StaffEventProvider> staffEventProvider;

	@Mock
	private StaffEventProvider staffEvents;

	@Test
	void currentUserIncludesClubMembershipsAndStaffEvents() {
		Account account = activeAccount();
		ClubMembershipSummary summary = new ClubMembershipSummary(UUID.randomUUID(), "CLB Guitar", "GTR", null, null,
			"Âm nhạc", "ACTIVE", null, List.of("Chủ nhiệm"), 1, "ACTIVE");
		when(accountService.getCurrent(account.getId())).thenReturn(account);
		when(membershipProvider.getIfAvailable()).thenReturn(provider);
		when(provider.membershipsOf(account.getId())).thenReturn(List.of(summary));
		StaffEventSummary staffEvent = new StaffEventSummary(UUID.randomUUID(), "Đêm nhạc", UUID.randomUUID(),
			"CLB Truyền thông", "Cộng tác viên");
		when(staffEventProvider.getIfAvailable()).thenReturn(staffEvents);
		when(staffEvents.staffEventsOf(account.getId())).thenReturn(List.of(staffEvent));

		CurrentUserResponse response = service().current(account.getId());

		assertThat(response.id()).isEqualTo(account.getId().toString());
		assertThat(response.memberships()).containsExactly(summary);
		assertThat(response.staffEvents()).containsExactly(staffEvent);
	}

	@Test
	void noProviderMeansNoMemberships() {
		Account account = activeAccount();
		when(membershipProvider.getIfAvailable()).thenReturn(null);

		CurrentUserResponse response = service().describe(account);

		assertThat(response.memberships()).isEmpty();
		assertThat(response.staffEvents()).isEmpty();
	}

	@Test
	void adminNeverHasMemberships() {
		Account account = activeAccount();
		account.grantAdmin();

		CurrentUserResponse response = service().describe(account);

		assertThat(response.accountType()).isEqualTo("ADMIN");
		assertThat(response.memberships()).isEmpty();
		assertThat(response.staffEvents()).isEmpty();
		verifyNoInteractions(membershipProvider, staffEventProvider);
	}

	private CurrentUserService service() {
		return new CurrentUserService(accountService, membershipProvider, staffEventProvider);
	}

	private static Account activeAccount() {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");
		account.activate();
		ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
		return account;
	}

}
