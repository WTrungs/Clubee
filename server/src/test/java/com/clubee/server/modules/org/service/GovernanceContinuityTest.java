package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GovernanceContinuityTest {
	@Mock MembershipQuery memberships;
	@Mock TermApi terms;
	@Mock PositionAssignmentRepository positions;
	@Mock ClubRoleRepository roles;
	@Mock ClubRolePermissionRepository permissions;
	private final UUID club = UUID.randomUUID();
	private final UUID person = UUID.randomUUID();
	private final UUID termId = UUID.randomUUID();
	private final LocalDate today = LocalDate.of(2026, 6, 1);
	private final LocalDate end = LocalDate.of(2026, 12, 31);

	@Test
	void mergesAdjacentAndOverlappingCoverageButRejectsOneDayGap() {
		assertThat(GovernanceContinuity.covers(List.of(new GovernanceContinuity.Interval(today.plusDays(3), end),
			new GovernanceContinuity.Interval(today, today.plusDays(2))), today, end)).isTrue();
		assertThat(GovernanceContinuity.covers(List.of(new GovernanceContinuity.Interval(today, today.plusDays(1)),
			new GovernanceContinuity.Interval(today.plusDays(3), end)), today, end)).isFalse();
		assertThat(GovernanceContinuity.covers(List.of(new GovernanceContinuity.Interval(today, LocalDate.MAX)), today, LocalDate.MAX)).isTrue();
	}

	@Test
	void permissionsFromDifferentRolesOnSamePersonDoNotSatisfyGovernance() {
		var first = role("Sửa");
		var second = role("Gán");
		setup(first, second);
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(ClubRolePermission.of(first.getId(), "ORG-06"),
			ClubRolePermission.of(second.getId(), "ORG-11")));
		assertThatThrownBy(() -> service().require(club)).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(com.clubee.server.common.exception.ErrorCode.LAST_ROLE_ADMIN);
	}

	@Test
	void oneRoleWithBothPermissionsProtectsRemainingTerm() {
		var role = role("Quản trị");
		setup(role);
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(ClubRolePermission.of(role.getId(), "ORG-06"),
			ClubRolePermission.of(role.getId(), "ORG-11")));
		service().require(club);
	}

	@Test
	void finiteRoleWindowCannotLeaveGovernanceGapLaterInTerm() {
		var role = role("Admin");
		role.configurePeriod(null, today.plusDays(1));
		setup(role);
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(ClubRolePermission.of(role.getId(), "ORG-06"),
			ClubRolePermission.of(role.getId(), "ORG-11")));
		assertThatThrownBy(() -> service().require(club)).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(com.clubee.server.common.exception.ErrorCode.LAST_ROLE_ADMIN);
	}

	private ClubRole role(String name) {
		var result = ClubRole.custom(club, name, 3, ScopeType.CLUB, "blue", person);
		ReflectionTestUtils.setField(result, "id", UUID.randomUUID());
		return result;
	}

	private void setup(ClubRole... fixtures) {
		when(terms.findCurrent(club)).thenReturn(Optional.of(new TermView(termId, club, "Nhiệm kỳ", today.minusMonths(1), end, TermStatus.RUNNING)));
		when(memberships.findActiveByClub(club)).thenReturn(List.of(new MembershipView(UUID.randomUUID(), club, person, MemberStatus.ACTIVE, today.minusMonths(1))));
		when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(fixtures));
		when(positions.findByClubId(club)).thenReturn(java.util.Arrays.stream(fixtures).map(role ->
			PositionAssignment.customStanding(club, person, role, ScopeType.CLUB, club, today, end, person, termId)).toList());
	}

	private GovernanceContinuity service() {
		return new GovernanceContinuity(memberships, terms, positions, roles, permissions,
			Clock.fixed(today.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC));
	}
}
