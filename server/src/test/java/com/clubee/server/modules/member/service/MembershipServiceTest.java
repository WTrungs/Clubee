package com.clubee.server.modules.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.member.api.JoinedMembershipView;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MembershipServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ACCOUNT_ID = UUID.randomUUID();

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

	@Mock
	private MembershipRepository membershipRepository;
	@Mock private ClubMutationLock clubMutationLock;
	@Mock private MembershipJournal journal;

	private MembershipService service;

	@BeforeEach
	void setUp() {
		service = new MembershipService(membershipRepository, clubMutationLock, journal,
			Clock.fixed(Instant.parse("2026-12-07T02:00:00Z"), ZoneOffset.UTC));
	}

	@Test
	void addFounderSavesActiveMembership() {
		when(membershipRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));

		MembershipView view = service.addFounder(CLUB_ID, ACCOUNT_ID, TODAY);
		var order = org.mockito.Mockito.inOrder(clubMutationLock, membershipRepository);
		order.verify(clubMutationLock).acquire(CLUB_ID);
		order.verify(membershipRepository).saveAndFlush(any());

		ArgumentCaptor<Membership> saved = ArgumentCaptor.forClass(Membership.class);
		verify(membershipRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getClubId()).isEqualTo(CLUB_ID);
		assertThat(saved.getValue().getAccountId()).isEqualTo(ACCOUNT_ID);
		assertThat(saved.getValue().getStatus()).isEqualTo(MemberStatus.ACTIVE);
		assertThat(saved.getValue().getJoinedOn()).isEqualTo(TODAY);
		assertThat(saved.getValue().getLeftOn()).isNull();
		assertThat(view.id()).isNotNull();
		assertThat(view.status()).isEqualTo(MemberStatus.ACTIVE);
		assertThat(view.canAccessClub()).isTrue();
	}

	@Test
	void findCurrentIgnoresLeftMemberships() {
		Membership membership = withId(Membership.founder(CLUB_ID, ACCOUNT_ID, TODAY));
		when(membershipRepository.findByClubIdAndAccountIdAndStatusNot(CLUB_ID, ACCOUNT_ID, MemberStatus.LEFT))
			.thenReturn(Optional.of(membership));

		Optional<MembershipView> view = service.findCurrent(CLUB_ID, ACCOUNT_ID);

		assertThat(view).map(MembershipView::clubId).contains(CLUB_ID);
	}

	@Test
	void joinedMembershipsCarryStatusAndDates() {
		Membership membership = withId(Membership.founder(CLUB_ID, ACCOUNT_ID, TODAY));
		when(membershipRepository.findByAccountIdAndJoinedOnIsNotNull(ACCOUNT_ID)).thenReturn(List.of(membership));

		assertThat(service.findJoinedByAccount(ACCOUNT_ID))
			.containsExactly(new JoinedMembershipView(CLUB_ID, MemberStatus.ACTIVE, TODAY, null, null));
	}

	@Test
	void countRosterCountsProbationActiveAndOnLeave() {
		when(membershipRepository.countByClubIdAndStatusIn(eq(CLUB_ID), eq(MemberStatus.ROSTER))).thenReturn(3L);

		assertThat(service.countRoster(CLUB_ID)).isEqualTo(3L);
		assertThat(MemberStatus.ROSTER)
			.containsExactlyInAnyOrder(MemberStatus.PROBATION, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE);
	}

	@Test
	void findCurrentByAccountInNoClubsSkipsQuery() {
		assertThat(service.findCurrentByAccountInClubs(ACCOUNT_ID, List.of())).isEmpty();
		verifyNoInteractions(membershipRepository);
	}

	@ParameterizedTest
	@CsvSource({
		"PENDING, false",
		"PROBATION, true",
		"ACTIVE, true",
		"ON_LEAVE, true",
		"LEFT, false"
	})
	void onlyRosterStatusesCanAccessClub(MemberStatus status, boolean canAccess) {
		MembershipView view = new MembershipView(UUID.randomUUID(), CLUB_ID, ACCOUNT_ID, status, TODAY);

		assertThat(view.canAccessClub()).isEqualTo(canAccess);
	}

	private static Membership withId(Membership membership) {
		ReflectionTestUtils.setField(membership, "id", UUID.randomUUID());
		return membership;
	}

}
