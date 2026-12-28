package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.EventRoleHolderView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.PositionView;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ClubAccessServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID TERM_ID = UUID.randomUUID();
	private List<PositionAssignment> fixturePositions = List.of();

	private static final LocalDate TERM_START = LocalDate.of(2026, 12, 7);

	private static final LocalDate TERM_END = LocalDate.of(2027, 12, 6);

	@Mock
	private PositionAssignmentRepository positionRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private TermApi termApi;

	@Mock
	private RoleProvisioningService roleProvisioning;

	@Mock
	private ClubRoleRepository clubRoles;

	@Mock private ClubMutationLock clubMutationLock;
	@Mock private PositionSnapshots snapshots;
	@Mock private PositionJournal journal;
	@Mock private com.clubee.server.modules.org.api.ScopedPermissionQuery scoped;
	@Mock private RoleHolderService holders;
	@Mock private com.clubee.server.modules.org.repository.ClubRolePermissionRepository rolePermissions;
	@Mock private com.clubee.server.modules.org.api.EventRoleHolderQuery eventHolders;

	@Test
	void customRoleRequiresValidClubActiveCustomRoleAndScope() {
		ClubRole role = customRole("Điều phối", ScopeType.CLUB);
		assertThatThrownBy(() -> PositionAssignment.customStanding(UUID.randomUUID(), ACCOUNT_ID, role, ScopeType.CLUB,
			CLUB_ID, TERM_START, TERM_END, ACCOUNT_ID)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> PositionAssignment.customStanding(CLUB_ID, ACCOUNT_ID, role, ScopeType.CLUB,
			UUID.randomUUID(), TERM_START, TERM_END, ACCOUNT_ID)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> PositionAssignment.customStanding(CLUB_ID, ACCOUNT_ID, role, ScopeType.DEPARTMENT,
			UUID.randomUUID(), TERM_START, TERM_END, ACCOUNT_ID)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> PositionAssignment.customStanding(CLUB_ID, ACCOUNT_ID, customRole("Sự kiện", ScopeType.EVENT), ScopeType.EVENT,
			UUID.randomUUID(), TERM_START, TERM_END, ACCOUNT_ID)).isInstanceOf(IllegalArgumentException.class);
		ClubRole template = ClubRole.template(CLUB_ID, PositionRole.PRESIDENT, 1, ScopeType.CLUB, "navy");
		ReflectionTestUtils.setField(template, "id", UUID.randomUUID());
		assertThatThrownBy(() -> PositionAssignment.customStanding(CLUB_ID, ACCOUNT_ID, template, ScopeType.CLUB,
			CLUB_ID, TERM_START, TERM_END, ACCOUNT_ID)).isInstanceOf(IllegalArgumentException.class);
		role.archive(java.time.Instant.now());
		assertThatThrownBy(() -> PositionAssignment.customStanding(CLUB_ID, ACCOUNT_ID, role, ScopeType.CLUB,
			CLUB_ID, TERM_START, TERM_END, ACCOUNT_ID)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> PositionAssignment.clubPosition(CLUB_ID, ACCOUNT_ID, PositionRole.CUSTOM,
			TERM_START, TERM_END, ACCOUNT_ID, UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void customRoleDisplaysItsOwnNameWithoutClubPermissions() {
		ClubRole first = customRole("Điều phối", ScopeType.CLUB);
		ClubRole second = customRole("Hậu cần", ScopeType.DEPARTMENT);
		givenPositions(customPosition(first, CLUB_ID, TERM_END), customPosition(second, UUID.randomUUID(), TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		when(clubRoles.findByClubIdAndIdInAndArchivedAtIsNull(any(), any())).thenReturn(List.of(first, second));

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.roles()).containsExactly(PositionRole.CUSTOM);
		assertThat(access.positionTitles()).containsExactlyInAnyOrder("Điều phối", "Hậu cần");
		assertThat(access.clubPermissions()).isEmpty();
		assertThat(access.isBoardMember()).isFalse();
	}

	@Test
	void customStandingPositionRetainsAccessUntilHandoverAndNeedsActiveMember() {
		ClubRole role = customRole("Điều phối", ScopeType.CLUB);
		givenPositions(customPosition(role, CLUB_ID, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		when(clubRoles.findByClubIdAndIdInAndArchivedAtIsNull(any(), any())).thenReturn(List.of(role));
		assertThat(serviceOn(TERM_END.plusDays(1)).accessOf(CLUB_ID, ACCOUNT_ID).positionTitles()).containsExactly("Điều phối");
		givenMember(MemberStatus.PROBATION);
		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void endedOrArchivedCustomRoleGivesNoAccess() {
		ClubRole role = customRole("Điều phối", ScopeType.CLUB);
		givenPositions(customPosition(role, CLUB_ID, TERM_END.minusDays(1)));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		when(clubRoles.findByClubIdAndIdInAndArchivedAtIsNull(any(), any())).thenReturn(List.of(role), List.of());
		assertThat(serviceOn(TERM_END).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void assignFounderCreatesClubScopedPresidentAssignedBySelf() {
		when(positionRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));
		ClubRole role = ClubRole.template(CLUB_ID, PositionRole.PRESIDENT, 1,
			com.clubee.server.modules.org.entity.ScopeType.CLUB, "navy");
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		when(clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(CLUB_ID, PositionRole.PRESIDENT)).thenReturn(Optional.of(role));

		PositionView view = serviceOn(TERM_START).assignFounder(CLUB_ID, ACCOUNT_ID, TERM_START, TERM_END);
		var order = org.mockito.Mockito.inOrder(clubMutationLock, clubRoles, positionRepository);
		order.verify(clubMutationLock).acquire(CLUB_ID);
		order.verify(clubRoles).findByClubIdAndTemplateKeyAndArchivedAtIsNull(CLUB_ID, PositionRole.PRESIDENT);
		order.verify(positionRepository).saveAndFlush(any());

		ArgumentCaptor<PositionAssignment> saved = ArgumentCaptor.forClass(PositionAssignment.class);
		verify(positionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getRole()).isEqualTo(PositionRole.PRESIDENT);
		assertThat(saved.getValue().getScopeId()).isEqualTo(CLUB_ID);
		assertThat(saved.getValue().getAssignedBy()).isEqualTo(ACCOUNT_ID);
		assertThat(view.id()).isNotNull();
		assertThat(view.endOn()).isEqualTo(TERM_END);
	}

	@Test
	void initializeRolesAcquiresClubLockFirst() {
		serviceOn(TERM_START).initializeRoles(CLUB_ID);
		var order = org.mockito.Mockito.inOrder(clubMutationLock, roleProvisioning);
		order.verify(clubMutationLock).acquire(CLUB_ID);
		order.verify(roleProvisioning).initialize(CLUB_ID);
	}

	@Test
	void founderPresidentGetsBoardDefaultsExceptLedger() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		EnumSet<PermissionKey> expected = EnumSet.allOf(PermissionKey.class);
		expected.remove(PermissionKey.RECORD_LEDGER);
		assertThat(access.roles()).containsExactly(PositionRole.PRESIDENT);
		assertThat(access.positionTitles()).containsExactly("Chủ nhiệm");
		assertThat(access.clubPermissions()).containsExactlyInAnyOrderElementsOf(expected);
		assertThat(access.isBoardMember()).isTrue();
		assertThat(access.isPresidency()).isTrue();
	}

	@Test
	void treasurerCannotEditPermissionsButRecordsLedger() {
		givenPositions(position(PositionRole.TREASURER, TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.can(PermissionKey.EDIT_PERMISSIONS)).isFalse();
		assertThat(access.can(PermissionKey.RECORD_LEDGER)).isTrue();
		assertThat(access.can(PermissionKey.CONFIGURE_CLUB)).isTrue();
		assertThat(access.isBoardMember()).isTrue();
		assertThat(access.isPresidency()).isFalse();
	}

	@Test
	void departmentHeadHasNoClubWidePermission() {
		givenPositions(position(PositionRole.DEPARTMENT_HEAD, TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.roles()).containsExactly(PositionRole.DEPARTMENT_HEAD);
		assertThat(access.positionTitles()).containsExactly("Trưởng ban");
		assertThat(access.clubPermissions()).isEmpty();
		assertThat(access.isBoardMember()).isFalse();
	}

	@Test
	void holderOfSeveralPositionsGetsUnion() {
		givenPositions(position(PositionRole.TREASURER, TERM_START, TERM_END),
			position(PositionRole.VICE_PRESIDENT, TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.positionTitles()).containsExactly("Phó chủ nhiệm", "Thủ quỹ");
		assertThat(access.can(PermissionKey.EDIT_PERMISSIONS)).isTrue();
		assertThat(access.can(PermissionKey.RECORD_LEDGER)).isTrue();
	}

	@Test
	void positionOutsideItsDatesGivesNoAccess() {
		givenPositions(president(TERM_START.plusDays(1), TERM_END),
			president(TERM_START.minusMonths(2), TERM_START.minusDays(1)));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void openEndedStandingPositionDoesNotGrantAccess() {
		givenPositions(president(TERM_START, null));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_END.plusYears(3)).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void standingPositionNeedsActiveMember() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ON_LEAVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void eventLeadDoesNotGrantClubWideAccess() {
		givenPositions(position(PositionRole.EVENT_LEAD, TERM_START, null));
		givenMember(MemberStatus.PROBATION);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.roles()).isEmpty();
		assertThat(access.positionTitles()).isEmpty();
		assertThat(access.clubPermissions()).isEmpty();
	}

	@Test
	void nonMemberHasNoAccess() {
		givenPositions(president(TERM_START, TERM_END));
		when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID)).thenReturn(Optional.empty());

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void noPositionMeansNoAccess() {
		givenPositions();

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void boardKeepsPowerAfterOverdueTermUntilHandover() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_END.plusMonths(2)).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.isPresidency()).isTrue();
		assertThat(access.can(PermissionKey.CONFIGURE_CLUB)).isTrue();
	}

	@Test
	void positionEndingBeforeTermEndExpiresNormally() {
		givenPositions(president(TERM_START, TERM_END.minusMonths(1)));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_END.plusDays(1)).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void roleOutsideItsPeriodGivesNoAccess() {
		PositionAssignment position = president(TERM_START, TERM_END);
		givenPositions(position);
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubRole expired = activeRole(position.getClubRoleId());
		expired.configurePeriod(null, TERM_START);
		when(clubRoles.findByClubIdAndArchivedAtIsNull(CLUB_ID)).thenReturn(List.of(expired));

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID).roles()).containsExactly(PositionRole.PRESIDENT);
		assertThat(serviceOn(TERM_START.plusDays(1)).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void judgeIsListedOnlyForAnActiveMemberWithoutReadingOtherHolders() {
		ClubRole role = ClubRole.template(CLUB_ID, PositionRole.JUDGE, 5, ScopeType.RECRUITMENT, "violet");
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		givenPositions(PositionAssignment.judge(CLUB_ID, ACCOUNT_ID, role, UUID.randomUUID(), TERM_START, ACCOUNT_ID));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID).roles()).containsExactly(PositionRole.JUDGE);
		givenMember(MemberStatus.ON_LEAVE);
		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
		verifyNoInteractions(holders);
	}

	@Test
	void positionExpiresWhenThereIsNoCurrentTerm() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.empty());

		assertThat(serviceOn(TERM_END.plusDays(1)).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void scopedPermissionUsesActualRoleGrantsAndRejectsUnresolvedData() {
		UUID department = UUID.randomUUID();
		var grants = new com.clubee.server.modules.org.api.ClubPermissionResult(
			com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, Map.of("TASK-01", Set.of(UUID.randomUUID())));
		when(scoped.permissionsOf(CLUB_ID, ACCOUNT_ID, "DEPARTMENT", department)).thenReturn(grants);
		var service = serviceOn(TERM_START);
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.TASK_01, AccessScope.department(department))).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_02, AccessScope.department(department))).isFalse();
		when(scoped.permissionsOf(CLUB_ID, ACCOUNT_ID, "CLUB", CLUB_ID)).thenReturn(new com.clubee.server.modules.org.api.ClubPermissionResult(
			com.clubee.server.modules.org.api.ClubPermissionResult.Status.INCONSISTENT_DATA, Map.of()));
		assertThat(service.permissionsAt(CLUB_ID, ACCOUNT_ID, AccessScope.club())).isEmpty();
	}

	@Test
	void permissionsAnywhereIncludesOnlyEffectiveRolesRequestedByCaller() {
		var role = customRole("Điều phối", ScopeType.CLUB);
		when(clubRoles.findByClubIdAndArchivedAtIsNull(CLUB_ID)).thenReturn(List.of(role));
		when(holders.find(CLUB_ID, List.of(role))).thenReturn(new RoleHolderService.Holders(Map.of(), Map.of(role.getId(), Set.of(ACCOUNT_ID))));
		when(rolePermissions.findByRoleIdIn(List.of(role.getId()))).thenReturn(List.of(
			com.clubee.server.modules.org.entity.ClubRolePermission.of(role.getId(), "TASK-01")));
		assertThat(serviceOn(TERM_START).permissionsAnywhere(CLUB_ID, ACCOUNT_ID, Set.of(PositionRole.CUSTOM))).containsExactly(Permission.TASK_01);
	}

	@Test
	void holdersOfChecksWorkingMembersAndEventHoldersAgainstScopedGrants() {
		UUID eventHolder = UUID.randomUUID();
		UUID denied = UUID.randomUUID();
		UUID event = UUID.randomUUID();
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(List.of(
			memberView(ACCOUNT_ID, MemberStatus.ACTIVE), memberView(denied, MemberStatus.ACTIVE)));
		when(eventHolders.findByClub(CLUB_ID)).thenReturn(List.of(
			new EventRoleHolderView(PositionRole.EVENT_LEAD, eventHolder)));
		var granted = new com.clubee.server.modules.org.api.ClubPermissionResult(
			com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, Map.of("TASK-01", Set.of(UUID.randomUUID())));
		var empty = new com.clubee.server.modules.org.api.ClubPermissionResult(
			com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, Map.of());
		when(scoped.permissionsOf(CLUB_ID, ACCOUNT_ID, "EVENT", event)).thenReturn(granted);
		when(scoped.permissionsOf(CLUB_ID, eventHolder, "EVENT", event)).thenReturn(granted);
		when(scoped.permissionsOf(CLUB_ID, denied, "EVENT", event)).thenReturn(empty);

		assertThat(serviceOn(TERM_START).holdersOf(CLUB_ID, Permission.TASK_01, AccessScope.event(event)))
			.containsExactlyInAnyOrder(ACCOUNT_ID, eventHolder);
	}

	@Test
	void holdersOfSkipsPermissionLookupWhenThereAreNoCandidates() {
		assertThat(serviceOn(TERM_START).holdersOf(CLUB_ID, Permission.TASK_01, AccessScope.club())).isEmpty();
		verifyNoInteractions(scoped);
	}

	private ClubAccessService serviceOn(LocalDate today) {
		Clock clock = Clock.fixed(today.atStartOfDay(ClockConfig.ZONE).plusHours(9).toInstant(), ClockConfig.ZONE);
		com.clubee.server.modules.org.api.ClubPermissionQuery query = (club, account) -> {
			var codes = new java.util.HashMap<String, java.util.Set<UUID>>();
			for (var position : fixturePositions) {
				if (!PositionRole.BOARD.contains(position.getRole())) continue;
				RoleTemplates.ALL.stream().filter(template -> template.key() == position.getRole())
					.flatMap(template -> template.permissions().stream())
					.forEach(code -> codes.computeIfAbsent(code, ignored -> new java.util.HashSet<>()).add(position.getClubRoleId()));
			}
			return new com.clubee.server.modules.org.api.ClubPermissionResult(
				com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, codes);
		};
		return new ClubAccessService(positionRepository, membershipQuery, termApi, clock, roleProvisioning, clubRoles, clubMutationLock, query, snapshots, journal, scoped, holders, rolePermissions, eventHolders, null);
	}

	private void givenPositions(PositionAssignment... positions) {
		fixturePositions = List.of(positions);
		org.mockito.Mockito.lenient().when(clubRoles.findByClubIdAndArchivedAtIsNull(CLUB_ID)).thenReturn(fixturePositions.stream()
			.map(PositionAssignment::getClubRoleId).distinct().map(ClubAccessServiceTest::activeRole).toList());
		when(positionRepository.findByClubIdAndAccountId(CLUB_ID, ACCOUNT_ID))
			.thenReturn(List.of(positions));
	}

	private void givenMember(MemberStatus status) {
		when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), CLUB_ID, ACCOUNT_ID, status, TERM_START)));
	}

	private void givenCurrentTerm() {
		when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.of(
			new TermView(TERM_ID, CLUB_ID, "Nhiệm kỳ đầu tiên", TERM_START, TERM_END, TermStatus.RUNNING)));
	}

	private static PositionAssignment president(LocalDate startOn, LocalDate endOn) {
		return position(PositionRole.PRESIDENT, startOn, endOn);
	}

	private static ClubRole customRole(String name, ScopeType scope) {
		ClubRole role = ClubRole.custom(CLUB_ID, name, 3, scope, "blue", ACCOUNT_ID);
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return role;
	}

	private static ClubRole activeRole(UUID id) {
		ClubRole role = ClubRole.custom(CLUB_ID, "Role", 3, ScopeType.CLUB, "blue", ACCOUNT_ID);
		ReflectionTestUtils.setField(role, "id", id);
		return role;
	}

	private static PositionAssignment customPosition(ClubRole role, UUID scopeId, LocalDate endOn) {
		return withId(PositionAssignment.customStanding(CLUB_ID, ACCOUNT_ID, role, role.getScopeType(), scopeId,
			TERM_START, endOn, ACCOUNT_ID));
	}

	private static PositionAssignment position(PositionRole role, LocalDate startOn, LocalDate endOn) {
		return withId(PositionAssignment.clubPosition(CLUB_ID, ACCOUNT_ID, role, startOn, endOn, ACCOUNT_ID, UUID.randomUUID()));
	}

	private static MembershipView memberView(UUID accountId, MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, status, TERM_START);
	}

	private static PositionAssignment withId(PositionAssignment position) {
		if (position.getRole().isStanding()) position.bindTerm(TERM_ID);
		ReflectionTestUtils.setField(position, "id", UUID.randomUUID());
		return position;
	}

}
