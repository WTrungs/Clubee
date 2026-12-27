package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.api.EventFundSource;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FinanceGateTest {

	private final UUID accountId = UUID.randomUUID();

	private final UUID eventId = UUID.randomUUID();

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private EventFundSource eventFundSource;

	@Mock
	private ClubMutationLock locks;

	private FinanceGate gate;

	@BeforeEach
	void setUp() {
		gate = new FinanceGate(clubQuery, membershipQuery, clubAccess, eventFundSource, locks);
		givenClub(false);
		lenient().when(eventFundSource.accessOf(CLUB_ID, accountId)).thenReturn(EventFundAccess.NONE);
	}

	@Test
	void memberKeepsClubPermissionsAndTheEventsTheyLead() {
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		when(clubAccess.permissionsAt(CLUB_ID, accountId, AccessScope.club())).thenReturn(Set.of(Permission.FIN_04));
		when(clubAccess.permissionsAnywhere(any(), any(), anySet())).thenReturn(Set.of(Permission.FIN_01));
		when(eventFundSource.accessOf(CLUB_ID, accountId))
			.thenReturn(new EventFundAccess(Set.of(eventId), Set.of(eventId)));

		FinanceViewer viewer = gate.enter(CLUB_ID, accountId);

		assertThat(viewer.member()).isTrue();
		assertThat(viewer.has(Permission.FIN_04)).isTrue();
		assertThat(viewer.leadPermissions()).containsExactly(Permission.FIN_01);
		assertThat(viewer.leads(FinanceFixtures.eventFund(eventId))).isTrue();
	}

	@Test
	void eventCrewFromOutsideEntersWithoutAnyClubPermission() {
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.empty());
		when(eventFundSource.accessOf(CLUB_ID, accountId))
			.thenReturn(new EventFundAccess(Set.of(), Set.of(eventId)));

		FinanceViewer viewer = gate.enter(CLUB_ID, accountId);

		assertThat(viewer.member()).isFalse();
		assertThat(viewer.clubPermissions()).isEmpty();
		assertThat(viewer.canViewFund(FinanceFixtures.eventFund(eventId))).isTrue();
		assertThat(viewer.canViewFund(FinanceFixtures.generalFund())).isFalse();
		assertThat(gate.tryEnter(CLUB_ID, accountId)).isPresent();
		verifyNoInteractions(clubAccess);
	}

	@Test
	void strangersAreRefused() {
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> gate.enter(CLUB_ID, accountId))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER));
		assertThat(gate.tryEnter(CLUB_ID, accountId)).isEmpty();
	}

	@Test
	void dissolvedClubIsReadOnlyForTheEventCrewToo() {
		givenClub(true);
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.empty());
		when(eventFundSource.accessOf(CLUB_ID, accountId))
			.thenReturn(new EventFundAccess(Set.of(), Set.of(eventId)));

		assertThatThrownBy(() -> gate.enterForWrite(CLUB_ID, accountId))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_DISSOLVED));
	}

	@Test
	void writeAcquiresClubMutationLock() {
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));

		gate.enterForWrite(CLUB_ID, accountId);

		verify(locks).acquire(CLUB_ID);
	}

	private void givenClub(boolean dissolved) {
		lenient().when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(
			new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), dissolved)));
	}

}
