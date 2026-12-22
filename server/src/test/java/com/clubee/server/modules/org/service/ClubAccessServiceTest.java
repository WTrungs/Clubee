package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.PositionView;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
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

	private static final LocalDate TERM_START = LocalDate.of(2026, 12, 7);

	private static final LocalDate TERM_END = LocalDate.of(2027, 12, 6);

	@Mock
	private PositionAssignmentRepository positionRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private TermApi termApi;

	@Test
	void assignFounderCreatesClubScopedPresidentAssignedBySelf() {
		when(positionRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));

		PositionView view = serviceOn(TERM_START).assignFounder(CLUB_ID, ACCOUNT_ID, TERM_START, TERM_END);

		ArgumentCaptor<PositionAssignment> saved = ArgumentCaptor.forClass(PositionAssignment.class);
		verify(positionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getRole()).isEqualTo(PositionRole.PRESIDENT);
		assertThat(saved.getValue().getScopeId()).isEqualTo(CLUB_ID);
		assertThat(saved.getValue().getAssignedBy()).isEqualTo(ACCOUNT_ID);
		assertThat(view.id()).isNotNull();
		assertThat(view.endOn()).isEqualTo(TERM_END);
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
	void openEndedPositionStaysInEffect() {
		givenPositions(president(TERM_START, null));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_END.plusYears(3)).accessOf(CLUB_ID, ACCOUNT_ID).isPresidency()).isTrue();
	}

	@Test
	void standingPositionNeedsActiveMember() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ON_LEAVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void eventLeadMayBeOnProbation() {
		givenPositions(position(PositionRole.EVENT_LEAD, TERM_START, null));
		givenMember(MemberStatus.PROBATION);
		givenCurrentTerm();

		AccessView access = serviceOn(TERM_START).accessOf(CLUB_ID, ACCOUNT_ID);

		assertThat(access.roles()).containsExactly(PositionRole.EVENT_LEAD);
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
	void positionExpiresWhenThereIsNoCurrentTerm() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.empty());

		assertThat(serviceOn(TERM_END.plusDays(1)).accessOf(CLUB_ID, ACCOUNT_ID)).isEqualTo(AccessView.NONE);
	}

	@Test
	void treasurerCanRecordIncome() {
		givenPositions(position(PositionRole.TREASURER, TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).can(CLUB_ID, ACCOUNT_ID, Permission.FIN_02, AccessScope.club())).isTrue();
	}

	@Test
	void presidentApprovesExpensesButDoesNotKeepLedger() {
		givenPositions(president(TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_04, AccessScope.club())).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_04, AccessScope.event(UUID.randomUUID())))
			.isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_03, AccessScope.club())).isFalse();
	}

	@Test
	void departmentHeadActsOnlyInsideOwnDepartment() {
		UUID departmentId = UUID.randomUUID();
		givenPositions(scoped(PositionRole.DEPARTMENT_HEAD, ScopeType.DEPARTMENT, departmentId));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_01, AccessScope.department(departmentId))).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_01, AccessScope.department(UUID.randomUUID())))
			.isFalse();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_01, AccessScope.club())).isFalse();
		assertThat(service.canAnywhere(CLUB_ID, ACCOUNT_ID, Permission.FIN_01,
			EnumSet.of(PositionRole.DEPARTMENT_HEAD, PositionRole.DEPARTMENT_VICE_HEAD))).isTrue();
		assertThat(service.canAnywhere(CLUB_ID, ACCOUNT_ID, Permission.FIN_01, EnumSet.of(PositionRole.EVENT_LEAD)))
			.isFalse();
		assertThat(service.canAnywhere(CLUB_ID, ACCOUNT_ID, Permission.FIN_04,
			EnumSet.of(PositionRole.DEPARTMENT_HEAD))).isFalse();
	}

	@Test
	void eventLeadCoversEventAndItsSubcommitteesOnly() {
		UUID eventId = UUID.randomUUID();
		givenPositions(scoped(PositionRole.EVENT_LEAD, ScopeType.EVENT, eventId));
		givenMember(MemberStatus.PROBATION);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_15, AccessScope.event(eventId))).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.TASK_01,
			AccessScope.subcommittee(UUID.randomUUID(), eventId))).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_15, AccessScope.event(UUID.randomUUID())))
			.isFalse();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_15, AccessScope.club())).isFalse();
	}

	@Test
	void subcommitteeLeadDoesNotReachParentEvent() {
		UUID eventId = UUID.randomUUID();
		UUID subcommitteeId = UUID.randomUUID();
		givenPositions(scoped(PositionRole.SUBCOMMITTEE_LEAD, ScopeType.SUBCOMMITTEE, subcommitteeId));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.TASK_01,
			AccessScope.subcommittee(subcommitteeId, eventId))).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.TASK_01, AccessScope.event(eventId))).isFalse();
	}

	@Test
	void leadRecordedWithClubScopeGetsNothingFromFinePermissions() {
		givenPositions(position(PositionRole.DEPARTMENT_HEAD, TERM_START, TERM_END),
			position(PositionRole.EVENT_LEAD, TERM_START, TERM_END));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_01, AccessScope.club())).isFalse();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.TASK_01, AccessScope.department(UUID.randomUUID())))
			.isFalse();
		assertThat(service.canAnywhere(CLUB_ID, ACCOUNT_ID, Permission.FIN_01,
			EnumSet.of(PositionRole.DEPARTMENT_HEAD, PositionRole.EVENT_LEAD))).isFalse();
	}

	@Test
	void scopesDoNotCrossBetweenDepartmentsAndEvents() {
		UUID departmentId = UUID.randomUUID();
		UUID eventId = UUID.randomUUID();
		givenPositions(scoped(PositionRole.DEPARTMENT_HEAD, ScopeType.DEPARTMENT, departmentId),
			scoped(PositionRole.EVENT_LEAD, ScopeType.EVENT, eventId));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_15, AccessScope.event(eventId))).isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.FIN_15, AccessScope.department(departmentId)))
			.isFalse();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.RPT_02, AccessScope.department(departmentId)))
			.isTrue();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.RPT_02, AccessScope.event(eventId))).isFalse();
		assertThat(service.can(CLUB_ID, ACCOUNT_ID, Permission.TASK_01, AccessScope.event(UUID.randomUUID())))
			.isFalse();
	}

	@Test
	void permissionSetsFollowScopeAndRoles() {
		UUID departmentId = UUID.randomUUID();
		givenPositions(position(PositionRole.TREASURER, TERM_START, TERM_END),
			scoped(PositionRole.DEPARTMENT_HEAD, ScopeType.DEPARTMENT, departmentId));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START);

		assertThat(service.permissionsAt(CLUB_ID, ACCOUNT_ID, AccessScope.club()))
			.containsAll(RoleTemplates.of(PositionRole.TREASURER).permissions())
			.doesNotContain(Permission.ORG_05);
		assertThat(service.permissionsAt(CLUB_ID, ACCOUNT_ID, AccessScope.department(departmentId)))
			.contains(Permission.RPT_02, Permission.FIN_02);
		assertThat(service.permissionsAnywhere(CLUB_ID, ACCOUNT_ID,
			EnumSet.of(PositionRole.DEPARTMENT_HEAD, PositionRole.DEPARTMENT_VICE_HEAD)))
			.containsExactlyInAnyOrderElementsOf(RoleTemplates.of(PositionRole.DEPARTMENT_HEAD).permissions());
	}

	@Test
	void permissionSetsAreEmptyWithoutEffectivePosition() {
		givenPositions();

		assertThat(serviceOn(TERM_START).permissionsAt(CLUB_ID, ACCOUNT_ID, AccessScope.club())).isEmpty();
	}

	@Test
	void expiredPositionGrantsNothing() {
		givenPositions(position(PositionRole.TREASURER, TERM_START.minusMonths(2), TERM_START.minusDays(1)));
		givenMember(MemberStatus.ACTIVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).can(CLUB_ID, ACCOUNT_ID, Permission.FIN_02, AccessScope.club())).isFalse();
	}

	@Test
	void standingRoleOnLeaveGrantsNothing() {
		givenPositions(position(PositionRole.TREASURER, TERM_START, TERM_END));
		givenMember(MemberStatus.ON_LEAVE);
		givenCurrentTerm();

		assertThat(serviceOn(TERM_START).can(CLUB_ID, ACCOUNT_ID, Permission.FIN_02, AccessScope.club())).isFalse();
	}

	@Test
	void holdersOfListsOnlyMembersWhosePositionGrantsPermissionNow() {
		UUID treasurerId = UUID.randomUUID();
		UUID headId = UUID.randomUUID();
		UUID probationViceId = UUID.randomUUID();
		UUID formerId = UUID.randomUUID();
		UUID leftId = UUID.randomUUID();
		when(positionRepository.findByClubIdAndRevokedAtIsNull(CLUB_ID)).thenReturn(List.of(
			president(TERM_START, TERM_END),
			positionOf(treasurerId, PositionRole.TREASURER, TERM_START, TERM_END),
			positionOf(headId, PositionRole.DEPARTMENT_HEAD, TERM_START, TERM_END),
			positionOf(probationViceId, PositionRole.VICE_PRESIDENT, TERM_START, TERM_END),
			positionOf(formerId, PositionRole.PRESIDENT, TERM_START.minusMonths(2), TERM_START.minusDays(1)),
			positionOf(leftId, PositionRole.PRESIDENT, TERM_START, TERM_END)));
		when(membershipQuery.findByStatuses(eq(CLUB_ID), any())).thenReturn(List.of(
			memberView(ACCOUNT_ID, MemberStatus.ACTIVE), memberView(treasurerId, MemberStatus.ACTIVE),
			memberView(headId, MemberStatus.ACTIVE), memberView(probationViceId, MemberStatus.PROBATION),
			memberView(formerId, MemberStatus.ACTIVE)));
		givenCurrentTerm();
		ClubAccessService service = serviceOn(TERM_START.plusDays(3));

		assertThat(service.holdersOf(CLUB_ID, Permission.FIN_04, AccessScope.club()))
			.containsExactlyInAnyOrder(ACCOUNT_ID, treasurerId);
		assertThat(service.holdersOf(CLUB_ID, Permission.FIN_03, AccessScope.club())).containsExactly(treasurerId);
	}

	@Test
	void holdersOfSkipsMembershipLookupWhenNoPositionGrants() {
		when(positionRepository.findByClubIdAndRevokedAtIsNull(CLUB_ID)).thenReturn(List.of());

		assertThat(serviceOn(TERM_START).holdersOf(CLUB_ID, Permission.FIN_04, AccessScope.club())).isEmpty();
		verifyNoInteractions(membershipQuery);
	}

	private ClubAccessService serviceOn(LocalDate today) {
		Clock clock = Clock.fixed(today.atStartOfDay(ClockConfig.ZONE).plusHours(9).toInstant(), ClockConfig.ZONE);
		return new ClubAccessService(positionRepository, membershipQuery, termApi, clock);
	}

	private void givenPositions(PositionAssignment... positions) {
		when(positionRepository.findByClubIdAndAccountIdAndRevokedAtIsNull(CLUB_ID, ACCOUNT_ID))
			.thenReturn(List.of(positions));
	}

	private void givenMember(MemberStatus status) {
		when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), CLUB_ID, ACCOUNT_ID, status, TERM_START)));
	}

	private void givenCurrentTerm() {
		when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.of(
			new TermView(UUID.randomUUID(), CLUB_ID, "Nhiệm kỳ đầu tiên", TERM_START, TERM_END, TermStatus.RUNNING)));
	}

	private static PositionAssignment president(LocalDate startOn, LocalDate endOn) {
		return position(PositionRole.PRESIDENT, startOn, endOn);
	}

	private static PositionAssignment position(PositionRole role, LocalDate startOn, LocalDate endOn) {
		return withId(PositionAssignment.clubPosition(CLUB_ID, ACCOUNT_ID, role, startOn, endOn, ACCOUNT_ID));
	}

	private static PositionAssignment scoped(PositionRole role, ScopeType scopeType, UUID scopeId) {
		return withId(PositionAssignment.scopedPosition(CLUB_ID, ACCOUNT_ID, role, scopeType, scopeId, TERM_START,
			null, ACCOUNT_ID));
	}

	private static PositionAssignment positionOf(UUID accountId, PositionRole role, LocalDate startOn,
		LocalDate endOn) {
		return withId(PositionAssignment.clubPosition(CLUB_ID, accountId, role, startOn, endOn, ACCOUNT_ID));
	}

	private static MembershipView memberView(UUID accountId, MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, status, TERM_START);
	}

	private static PositionAssignment withId(PositionAssignment position) {
		ReflectionTestUtils.setField(position, "id", UUID.randomUUID());
		return position;
	}

}
