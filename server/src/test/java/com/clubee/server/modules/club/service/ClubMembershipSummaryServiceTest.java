package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubAccess;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClubMembershipSummaryServiceTest {

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@InjectMocks
	private ClubMembershipSummaryService service;

	@Test
	void describesCurrentMembershipsWithEnumNames() {
		Club club = ClubFixtures.club();
		club.changeStatus(ClubStatus.SUSPENDED);
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID))
			.thenReturn(List.of(ClubFixtures.membership(MemberStatus.ON_LEAVE)));
		when(clubRepository.findByIdIn(List.of(CLUB_ID))).thenReturn(List.of(club));
		when(membershipQuery.countRoster(CLUB_ID)).thenReturn(4L);
		when(clubAccess.accessOf(CLUB_ID, ACCOUNT_ID)).thenReturn(ClubFixtures.BOARD);

		ClubMembershipSummary summary = service.membershipsOf(ACCOUNT_ID).getFirst();

		assertThat(summary.clubId()).isEqualTo(CLUB_ID);
		assertThat(summary.memberStatus()).isEqualTo("ON_LEAVE");
		assertThat(summary.clubStatus()).isEqualTo("SUSPENDED");
		assertThat(summary.positionTitles()).containsExactly("Chủ nhiệm");
		assertThat(summary.memberCount()).isEqualTo(4);
		assertThat(summary.logoUrl()).isNull();
	}

	@Test
	void returnsNothingWithoutCurrentMembership() {
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID)).thenReturn(List.of());

		assertThat(service.membershipsOf(ACCOUNT_ID)).isEmpty();
	}

}
