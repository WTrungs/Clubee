package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.EventRoleHolderView;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RoleHolderServiceTest {
	@Mock PositionAssignmentRepository positions;
	@Mock DepartmentRepository departments;
	@Mock MembershipQuery memberships;
	@Mock TermApi terms;
	@Mock EventRoleHolderQuery events;
	private final UUID club = UUID.randomUUID();
	private final UUID person = UUID.randomUUID();
	private final LocalDate today = LocalDate.of(2026, 6, 1);
	private final TermView term = new TermView(UUID.randomUUID(), club, "Nhiệm kỳ", today.minusMonths(3), today.plusMonths(3), TermStatus.RUNNING);

	@Test
	void countsFutureHoldersButOnlyCurrentPositionsAreEffectiveAndDeduplicatesPeople() {
		setup();
		var role = role(ScopeType.CLUB);
		var future = position(role, club, today.plusDays(1), term.endOn());
		when(positions.findByClubId(club)).thenReturn(List.of(future, future));
		var result = service().find(club, List.of(role));
		assertThat(result.listed().get(role.getId())).containsExactly(person);
		assertThat(result.effective()).isEmpty();
	}

	@Test
	void keepsTermEndPositionsUntilHandoverButExcludesEarlyExpiryAndRevocations() {
		setup();
		var overdue = new TermView(term.id(), club, term.name(), term.startOn(), today.minusDays(1), TermStatus.HANDING_OVER);
		when(terms.findCurrent(club)).thenReturn(Optional.of(overdue));
		var role = role(ScopeType.CLUB);
		var held = position(role, club, term.startOn(), overdue.endOn());
		var early = position(role, club, term.startOn(), today.minusDays(2));
		var revoked = position(role, club, term.startOn(), overdue.endOn());
		ReflectionTestUtils.setField(revoked, "revokedAt", Instant.parse("2026-05-31T00:00:00Z"));
		when(positions.findByClubId(club)).thenReturn(List.of(held, early, revoked));
		assertThat(service().find(club, List.of(role)).effective().get(role.getId())).containsExactly(person);
	}

	@Test
	void missingDepartmentBlocksLookupAndClosedDepartmentDoesNotCount() {
		setup();
		var role = role(ScopeType.DEPARTMENT);
		UUID departmentId = UUID.randomUUID();
		when(positions.findByClubId(club)).thenReturn(List.of(position(role, departmentId, today, term.endOn())));
		assertThatThrownBy(() -> service().find(club, List.of(role))).isInstanceOf(BusinessException.class);
		var department = Department.create(club, term.id(), "Ban học tập", "");
		ReflectionTestUtils.setField(department, "id", departmentId);
		when(departments.findByClubIdAndIdIn(any(), any())).thenReturn(List.of(department));
		assertThat(service().find(club, List.of(role)).effective().get(role.getId())).containsExactly(person);
		department.close(today, "Kết thúc");
		assertThat(service().find(club, List.of(role)).listed()).isEmpty();
	}

	@Test
	void eventRolesWorkWithoutCurrentTermAndAreDeduplicated() {
		var role = ClubRole.template(club, PositionRole.EVENT_LEAD, 3, ScopeType.EVENT, "blue");
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		when(events.findByClub(club)).thenReturn(List.of(new EventRoleHolderView(PositionRole.EVENT_LEAD, person),
			new EventRoleHolderView(PositionRole.EVENT_LEAD, person)));
		assertThat(service().find(club, List.of(role)).listed().get(role.getId())).containsExactly(person);
	}

	@Test
	void doesNotGuessFutureRevocationOrWrongClubScope() {
		setup();
		var role = role(ScopeType.CLUB);
		var revoked = position(role, club, today, term.endOn());
		ReflectionTestUtils.setField(revoked, "revokedAt", Instant.parse("2026-05-31T00:00:00Z"));
		when(positions.findByClubId(club)).thenReturn(List.of(revoked));
		assertThatThrownBy(() -> service().find(club, List.of(role))).isInstanceOf(BusinessException.class);
		var wrongScope = position(role, club, today, term.endOn());
		ReflectionTestUtils.setField(wrongScope, "scopeId", UUID.randomUUID());
		when(positions.findByClubId(club)).thenReturn(List.of(wrongScope));
		assertThatThrownBy(() -> service().find(club, List.of(role))).isInstanceOf(BusinessException.class);
	}

	@Test
	void canceledUpcomingPositionDoesNotCountAsAHeldRole() {
		setup();
		var role = role(ScopeType.CLUB);
		var canceled = position(role, club, today.plusDays(1), term.endOn());
		canceled.revoke(today, Instant.parse("2026-06-01T05:00:00Z"), "Hủy chức vụ trước khi bắt đầu");
		when(positions.findByClubId(club)).thenReturn(List.of(canceled));
		assertThat(service().find(club, List.of(role)).listed()).isEmpty();
	}

	@Test
	void expiredRoleKeepsItsListedHolderAndWideningDoesNotResurrectRevokedAssignment() {
		setup();
		var role = role(ScopeType.CLUB);
		var held = position(role, club, today, term.endOn());
		when(positions.findByClubId(club)).thenReturn(List.of(held));
		role.configurePeriod(null, today.minusDays(1));
		var expired = service().find(club, List.of(role));
		assertThat(expired.listed().get(role.getId())).containsExactly(person);
		assertThat(expired.effective()).isEmpty();
		role.configurePeriod(today, today);
		assertThat(service().find(club, List.of(role)).effective().get(role.getId())).containsExactly(person);
		held.revoke(today.minusDays(1), Instant.parse("2026-06-01T05:00:00Z"), "Canceled before start");
		role.configurePeriod(null, null);
		assertThat(service().find(club, List.of(role)).effective()).isEmpty();
	}

	private void setup() {
		when(terms.findCurrent(club)).thenReturn(Optional.of(term));
		when(memberships.findActiveByClub(club)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), club, person, MemberStatus.ACTIVE, term.startOn())));
	}

    @Test
    void judgeRolePeriodAndSourceAreIndependentFromCurrentTermAndKeepListedHolders() {
        var role = ClubRole.template(club, PositionRole.JUDGE, 5, ScopeType.RECRUITMENT, "violet");
        ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
        var scope = UUID.randomUUID();
        var position = PositionAssignment.judge(club, person, role, scope, today, person);
        when(positions.findByClubId(club)).thenReturn(List.of(position));
        when(recruitment.assigned(club, scope, person)).thenReturn(true);
        when(memberships.findCurrent(club, person)).thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), club, person, MemberStatus.ACTIVE, today)));
        role.configurePeriod(today.plusDays(1), null);
        assertThat(service().find(club, List.of(role)).listed().get(role.getId())).containsExactly(person);
        assertThat(service().find(club, List.of(role)).effective()).isEmpty();
        role.configurePeriod(null, null);
        assertThat(service().find(club, List.of(role)).effective().get(role.getId())).containsExactly(person);
        when(memberships.findCurrent(club, person)).thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), club, person, MemberStatus.LEFT, today)));
        assertThat(service().find(club, List.of(role)).effective()).isEmpty();
        lenient().when(memberships.findCurrent(club, person)).thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), club, person, MemberStatus.ACTIVE, today)));
        position.finishRecruitment(today, Instant.parse("2026-06-01T05:00:00Z"), "Đóng đợt tuyển");
        role.configurePeriod(null, today.plusDays(10));
        assertThat(service().find(club, List.of(role)).listed()).isEmpty();
        assertThat(service().find(club, List.of(role)).effective()).isEmpty();
    }

	private ClubRole role(ScopeType scope) {
		var role = ClubRole.custom(club, "Cố vấn", 3, scope, "blue", person);
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return role;
	}

	private PositionAssignment position(ClubRole role, UUID scopeId, LocalDate start, LocalDate end) {
		var position = PositionAssignment.customStanding(club, person, role, role.getScopeType(), scopeId, start, end, person);
		position.bindTerm(term.id());
		return position;
	}

	@Mock com.clubee.server.modules.org.api.RecruitmentRoleSource recruitment;

	private RoleHolderService service() {
		return new RoleHolderService(positions, departments, memberships, terms, events, recruitment,
			Clock.fixed(Instant.parse("2026-06-01T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")));
	}
}
