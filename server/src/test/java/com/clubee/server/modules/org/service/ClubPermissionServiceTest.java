package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionResult.Status;
import com.clubee.server.modules.org.api.PositionRole;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ClubPermissionServiceTest {

	private static final UUID CLUB = UUID.randomUUID();
	private static final UUID PERSON = UUID.randomUUID();
	private static final LocalDate START = LocalDate.of(2026, 1, 1);
	private static final LocalDate END = LocalDate.of(2026, 12, 31);

	@Mock private MembershipQuery memberships;
	@Mock private TermApi terms;
	@Mock private PositionAssignmentRepository positions;
	@Mock private ClubRoleRepository roles;
	@Mock private ClubRolePermissionRepository permissions;

	@Test
	void nonActiveMemberHasNoPermissions() {
		for (MemberStatus status : List.of(MemberStatus.PENDING, MemberStatus.PROBATION, MemberStatus.ON_LEAVE, MemberStatus.LEFT)) {
			member(status);
			var result = service(START).permissionsOf(CLUB, PERSON);
			assertThat(result.status()).isEqualTo(Status.RESOLVED);
			assertThat(result.roleIdsByPermission()).isEmpty();
		}
	}

	@Test
	void missingTermIsDistinctFromAnEmptyResult() {
		member(MemberStatus.ACTIVE);
		when(terms.findCurrent(CLUB)).thenReturn(Optional.empty());
		assertThat(service(START).permissionsOf(CLUB, PERSON).status()).isEqualTo(Status.NO_CURRENT_TERM);
	}

	@Test
	void keepsRoleSourcesSeparateWhileCombiningPermissions() {
		ClubRole first = role();
		ClubRole second = role();
		setup(List.of(position(first, START, END), position(second, START, END)), List.of(first, second), TermStatus.RUNNING);
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(
			ClubRolePermission.of(first.getId(), "ORG-06"), ClubRolePermission.of(second.getId(), "ORG-11"),
			ClubRolePermission.of(first.getId(), "ORG-04"), ClubRolePermission.of(second.getId(), "ORG-04")));
		var result = service(START).permissionsOf(CLUB, PERSON);
		assertThat(result.status()).isEqualTo(Status.RESOLVED);
		assertThat(result.roleIdsByPermission()).containsEntry("ORG-06", Set.of(first.getId()))
			.containsEntry("ORG-11", Set.of(second.getId())).containsEntry("ORG-04", Set.of(first.getId(), second.getId()));
	}

	@Test
	void standingRoleEndingWithTermRemainsEffectiveDuringOverdueHandover() {
		ClubRole role = role();
		setup(List.of(position(role, START, END)), List.of(role), TermStatus.HANDING_OVER);
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(ClubRolePermission.of(role.getId(), "ORG-11")));
		assertThat(service(END.plusDays(1)).permissionsOf(CLUB, PERSON).roleIdsByPermission())
			.containsEntry("ORG-11", Set.of(role.getId()));
	}

	@Test
	void earlierEndingPositionExpiresAndArchivedRoleIsExcluded() {
		ClubRole expired = role();
		ClubRole archived = role();
		PositionAssignment expiredPosition = position(expired, START, END.minusDays(2));
		PositionAssignment archivedPosition = position(archived, START, END);
		archived.archive(Instant.parse("2026-06-01T00:00:00Z"));
		setup(List.of(expiredPosition, archivedPosition), List.of(expired, archived), TermStatus.RUNNING);
		var result = service(END).permissionsOf(CLUB, PERSON);
		assertThat(result.status()).isEqualTo(Status.RESOLVED);
		assertThat(result.roleIdsByPermission()).isEmpty();
	}

	@Test
	void futureAndDepartmentPositionsAreExcluded() {
		ClubRole role = role();
		PositionAssignment upcoming = position(role, START.plusDays(1), END);
		PositionAssignment department = position(role, START, END);
		ReflectionTestUtils.setField(department, "scopeType", ScopeType.DEPARTMENT);
		member(MemberStatus.ACTIVE);
		when(terms.findCurrent(CLUB)).thenReturn(Optional.of(new TermView(UUID.randomUUID(), CLUB, "Nhiệm kỳ", START, END, TermStatus.RUNNING)));
		when(positions.findByClubIdAndAccountId(CLUB, PERSON)).thenReturn(List.of(upcoming, department));
		var result = service(START).permissionsOf(CLUB, PERSON);
		assertThat(result.status()).isEqualTo(Status.RESOLVED);
		assertThat(result.roleIdsByPermission()).isEmpty();
	}

	@Test
	void revokedPositionPastItsLastDayIsExcluded() {
		ClubRole role = role();
		PositionAssignment position = position(role, START, END.minusDays(1));
		ReflectionTestUtils.setField(position, "revokedAt", Instant.parse("2026-06-01T00:00:00Z"));
		setup(List.of(position), List.of(role), TermStatus.RUNNING);
		assertThat(service(END).permissionsOf(CLUB, PERSON).roleIdsByPermission()).isEmpty();
		assertThat(service(END).permissionsOf(CLUB, PERSON).status()).isEqualTo(Status.RESOLVED);
	}

	@Test
	void positionWithMissingRoleIsIndeterminate() {
		ClubRole role = role();
		setup(List.of(position(role, START, END)), List.of(), TermStatus.RUNNING);
		assertThat(service(START).permissionsOf(CLUB, PERSON).status()).isEqualTo(Status.INCONSISTENT_DATA);
	}

	@Test
	void ambiguousRevocationBlocksAllPermissions() {
		ClubRole role = role();
		PositionAssignment position = position(role, START, END);
		ReflectionTestUtils.setField(position, "revokedAt", Instant.parse("2026-06-01T00:00:00Z"));
		setup(List.of(position), List.of(role), TermStatus.RUNNING);
		var result = service(LocalDate.of(2026, 7, 1)).permissionsOf(CLUB, PERSON);
		assertThat(result.status()).isEqualTo(Status.INCONSISTENT_DATA);
		assertThat(result.roleIdsByPermission()).isEmpty();
	}

	@Test
	void termOverlapAndMissingEndAreIndeterminate() {
		ClubRole role = role();
		PositionAssignment position = position(role, START, END);
		ReflectionTestUtils.setField(position, "startOn", START.minusDays(1));
		setup(List.of(position), List.of(role), TermStatus.RUNNING);
		assertThat(service(START).permissionsOf(CLUB, PERSON).status()).isEqualTo(Status.INCONSISTENT_DATA);
		ReflectionTestUtils.setField(position, "startOn", START);
		ReflectionTestUtils.setField(position, "endOn", null);
		assertThat(service(START).permissionsOf(CLUB, PERSON).status()).isEqualTo(Status.INCONSISTENT_DATA);
	}

	@Test
	void unknownPermissionMakesResultIndeterminate() {
		ClubRole role = role();
		setup(List.of(position(role, START, END)), List.of(role), TermStatus.RUNNING);
		when(permissions.findByRoleIdIn(any())).thenReturn(List.of(ClubRolePermission.of(role.getId(), "NO-01")));
		assertThat(service(START).permissionsOf(CLUB, PERSON).status()).isEqualTo(Status.INCONSISTENT_DATA);
	}

	private void member(MemberStatus status) {
		when(memberships.findCurrent(CLUB, PERSON)).thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), CLUB, PERSON, status, START)));
	}

	private void setup(List<PositionAssignment> assignments, List<ClubRole> clubRoles, TermStatus status) {
		member(MemberStatus.ACTIVE);
		UUID termId = UUID.randomUUID();
		assignments.forEach(position -> position.bindTerm(termId));
		when(terms.findCurrent(CLUB)).thenReturn(Optional.of(new TermView(termId, CLUB, "Nhiệm kỳ", START, END, status)));
		when(positions.findByClubIdAndAccountId(CLUB, PERSON)).thenReturn(assignments);
		when(roles.findByClubIdAndIdIn(eq(CLUB), any())).thenReturn(clubRoles);
	}

	private ClubPermissionService service(LocalDate day) {
		Clock clock = Clock.fixed(day.atStartOfDay(ClockConfig.ZONE).toInstant(), ClockConfig.ZONE);
		return new ClubPermissionService(memberships, terms, positions, roles, permissions, new PermissionCatalog(), clock);
	}

	private static ClubRole role() {
		ClubRole role = ClubRole.custom(CLUB, "Điều phối", 3, ScopeType.CLUB, "blue", PERSON);
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return role;
	}

	private static PositionAssignment position(ClubRole role, LocalDate start, LocalDate end) {
		return PositionAssignment.customStanding(CLUB, PERSON, role, ScopeType.CLUB, CLUB, start, end, PERSON);
	}

}
