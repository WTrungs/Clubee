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
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

	@Mock
	private DepartmentQuery departmentQuery;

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
		assertThat(summary.coverUrl()).isNull();
		assertThat(summary.departmentName()).isNull();
	}

	@Test
	void namesTheMainDepartment() {
		UUID departmentId = UUID.randomUUID();
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID)).thenReturn(List.of(new MembershipView(UUID.randomUUID(),
			CLUB_ID, ACCOUNT_ID, MemberStatus.ACTIVE, ClubFixtures.TODAY, departmentId)));
		when(clubRepository.findByIdIn(List.of(CLUB_ID))).thenReturn(List.of(ClubFixtures.club()));
		when(clubAccess.accessOf(CLUB_ID, ACCOUNT_ID)).thenReturn(AccessView.NONE);
		when(departmentQuery.find(CLUB_ID, departmentId))
			.thenReturn(Optional.of(new DepartmentView(departmentId, "Ban Truyền thông")));

		assertThat(service.membershipsOf(ACCOUNT_ID).getFirst().departmentName()).isEqualTo("Ban Truyền thông");
	}

	@Test
	void pendingMemberSeesImagesOnlyWhileClubIsActive() {
		Club club = ClubFixtures.club();
		UUID logoId = UUID.randomUUID();
		UUID coverId = UUID.randomUUID();
		club.changeLogo(logoId);
		club.changeCover(coverId);
		String base = "/api/v1/public/clubs/" + CLUB_ID;
		when(clubRepository.findByIdIn(List.of(CLUB_ID))).thenReturn(List.of(club));
		when(clubAccess.accessOf(CLUB_ID, ACCOUNT_ID)).thenReturn(AccessView.NONE);

		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID))
			.thenReturn(List.of(ClubFixtures.membership(MemberStatus.PENDING)));
		ClubMembershipSummary whileActive = service.membershipsOf(ACCOUNT_ID).getFirst();
		club.changeStatus(ClubStatus.SUSPENDED);
		ClubMembershipSummary whileSuspended = service.membershipsOf(ACCOUNT_ID).getFirst();
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID))
			.thenReturn(List.of(ClubFixtures.membership(MemberStatus.PROBATION)));
		ClubMembershipSummary asMember = service.membershipsOf(ACCOUNT_ID).getFirst();

		assertThat(whileActive.logoUrl()).isEqualTo(base + "/logo?v=" + logoId);
		assertThat(whileActive.coverUrl()).isEqualTo(base + "/cover?v=" + coverId);
		assertThat(whileSuspended.logoUrl()).isNull();
		assertThat(whileSuspended.coverUrl()).isNull();
		assertThat(asMember.logoUrl()).isEqualTo(base + "/logo?v=" + logoId);
		assertThat(asMember.coverUrl()).isEqualTo(base + "/cover?v=" + coverId);
	}

	@Test
	void returnsNothingWithoutCurrentMembership() {
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID)).thenReturn(List.of());

		assertThat(service.membershipsOf(ACCOUNT_ID)).isEmpty();
	}

}
