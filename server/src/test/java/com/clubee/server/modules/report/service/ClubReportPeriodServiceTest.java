package com.clubee.server.modules.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriods;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClubReportPeriodServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final ReportPeriods PERIODS = new ReportPeriods(List.of(), List.of(), List.of());

	private final UUID accountId = UUID.randomUUID();

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private ReportPeriodApi periodApi;

	private ClubReportPeriodService service;

	@BeforeEach
	void setUp() {
		service = new ClubReportPeriodService(clubQuery, membershipQuery, clubAccess, periodApi);
		when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(new ClubSnapshot(CLUB_ID, "CLB Guitar",
			LocalDate.of(2020, 9, 1), false)));
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2025, 9, 1))));
		when(clubAccess.accessOf(CLUB_ID, accountId)).thenReturn(AccessView.NONE);
		when(periodApi.periods(CLUB_ID)).thenReturn(PERIODS);
	}

	@Test
	void unknownClubThenNonMemberThenPlainMember() {
		assertError(UUID.randomUUID(), ErrorCode.CLUB_NOT_FOUND);
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.PENDING, null)));
		assertError(CLUB_ID, ErrorCode.NOT_A_MEMBER);
		when(membershipQuery.findCurrent(CLUB_ID, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2025, 9, 1))));
		assertThatThrownBy(() -> service.periods(CLUB_ID, accountId))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(error.getDetailKey()).isEqualTo("error.report.forbidden.periods");
			});
		verify(periodApi, never()).periods(CLUB_ID);
	}

	@Test
	void boardWithClubReportPermissionSeesPeriods() {
		when(clubAccess.can(CLUB_ID, accountId, Permission.RPT_01, AccessScope.club())).thenReturn(true);

		assertThat(service.periods(CLUB_ID, accountId)).isSameAs(PERIODS);
	}

	@Test
	void departmentHeadOrViceHeadSeesPeriods() {
		when(clubAccess.accessOf(CLUB_ID, accountId)).thenReturn(new AccessView(
			Set.of(PositionRole.DEPARTMENT_VICE_HEAD), List.of("Phó ban"), Set.of()));
		assertThat(service.periods(CLUB_ID, accountId)).isSameAs(PERIODS);

		when(clubAccess.accessOf(CLUB_ID, accountId)).thenReturn(new AccessView(Set.of(PositionRole.EVENT_LEAD),
			List.of(), Set.of()));
		assertThatThrownBy(() -> service.periods(CLUB_ID, accountId)).isInstanceOf(BusinessException.class);
	}

	private void assertError(UUID clubId, ErrorCode code) {
		assertThatThrownBy(() -> service.periods(clubId, accountId)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
