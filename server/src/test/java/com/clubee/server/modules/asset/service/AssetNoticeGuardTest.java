package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssetNoticeGuardTest {

	private final UUID clubId = UUID.randomUUID();

	private final UUID loanId = UUID.randomUUID();

	private final UUID borrowerId = UUID.randomUUID();

	private final UUID managerId = UUID.randomUUID();

	@Mock
	private AssetLoanRepository loanRepository;

	@Mock
	private AssetGuard guard;

	@Test
	void loanOpensForItsBorrowerAndAssetManagersInTheClub() {
		givenLoan();
		when(guard.isRosterMember(eq(clubId), any())).thenReturn(true);
		when(guard.rightsOf(eq(clubId), any())).thenAnswer(call -> managerId.equals(call.getArgument(1))
			? Set.of(Permission.AST_05) : Set.of());

		assertThat(denialOf(borrowerId)).isEmpty();
		assertThat(denialOf(managerId)).isEmpty();
		assertThat(denialOf(UUID.randomUUID())).contains(AssetNoticeGuard.HIDDEN);
	}

	@Test
	void borrowerWhoLeftTheClubCannotOpenIt() {
		givenLoan();
		when(guard.isRosterMember(clubId, borrowerId)).thenReturn(false);

		assertThat(denialOf(borrowerId)).contains(AssetNoticeGuard.HIDDEN);
	}

	private void givenLoan() {
		LocalDate day = LocalDate.of(2026, 11, 12);
		when(loanRepository.findByIdAndClubId(loanId, clubId)).thenReturn(Optional.of(AssetLoan.request(clubId,
			UUID.randomUUID(), "Micro", borrowerId, "Trần Lan", 1, "Tập", day, day, Instant.EPOCH)));
	}

	private Optional<String> denialOf(UUID accountId) {
		return new AssetNoticeGuard(loanRepository, guard)
			.denialOf(accountId, NotificationTarget.assetLoan(clubId, loanId));
	}

}
