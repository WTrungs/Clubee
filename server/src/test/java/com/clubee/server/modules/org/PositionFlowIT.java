package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.dto.CreatePositionRequest;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.RevokePositionRequest;
import com.clubee.server.modules.org.dto.UpdateRoleRequest;
import com.clubee.server.modules.org.service.PersonnelHistoryService;
import com.clubee.server.modules.org.service.PositionQueryService;
import com.clubee.server.modules.org.service.PositionService;
import com.clubee.server.modules.org.service.RoleLifecycleService;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.org.api.AuditLog;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

@SpringBootTest
@Import(TestcontainersConfig.class)
class PositionFlowIT {
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired PositionService service;
	@Autowired PositionQueryService queries;
	@Autowired PersonnelHistoryService history;
	@Autowired RoleManagementService creates;
	@Autowired RoleLifecycleService roles;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;
	@Autowired com.clubee.server.modules.org.repository.DepartmentRepository departments;
	@MockitoSpyBean AuditLog audit;

	@Test
	void judgeCannotBeAssignedThroughStandingPositionFlow() {
		var f = fixture();
		var request = new CreatePositionRequest(f.other(), "JUDGE", null, UUID.randomUUID(), f.today(), f.term().endOn());
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request))
			.isInstanceOf(BusinessException.class).hasMessage("VALIDATION");
		assertThat(service.assignable(f.club(), f.actor())).noneMatch(role -> role.kind() == com.clubee.server.modules.org.api.PositionRole.JUDGE);
	}

	@Test
	void roleLookupFiltersBeforePagingAndOrdinaryMembersOnlySeeTheirOwnAssignments() {
		var f = fixture();
		var upcoming = service.assign(f.club(), f.actor(), request(f, f.today().plusDays(2)));
		var active = service.assign(f.club(), f.actor(), new CreatePositionRequest(f.actor(), "CUSTOM", f.role(), f.club(), f.today(), f.term().endOn()));
		var first = queries.list(f.club(), f.actor(), f.role(), null, null, null, null, null, "CURRENT", 0, 1);
		var second = queries.list(f.club(), f.actor(), f.role(), null, null, null, null, null, "CURRENT", 1, 1);
		assertThat(first.totalElements()).isEqualTo(2);
		assertThat(first.totalPages()).isEqualTo(2);
		assertThat(first.content()).extracting(item -> item.id()).containsExactly(active.id());
		assertThat(second.content()).extracting(item -> item.id()).containsExactly(upcoming.id());
		var own = queries.list(f.club(), f.other(), f.role(), null, null, null, null, null, "CURRENT", 0, 1);
		assertThat(own.totalElements()).isEqualTo(1);
		assertThat(own.totalPages()).isEqualTo(1);
		assertThat(own.content()).singleElement().satisfies(item -> {
			assertThat(item.id()).isEqualTo(upcoming.id());
			assertThat(item.status()).isEqualTo("UPCOMING");
			assertThat(item.revokeReason()).isNull();
		});
		var otherUser = queries.list(f.club(), f.other(), f.role(), null, null, null, f.actor(), null, "ALL", 0, 1);
		assertThat(otherUser.content()).isEmpty();
		assertThat(otherUser.totalElements()).isZero();
		assertThat(queries.list(f.club(), f.other(), null, null, null, null, null, null, "CURRENT", 0, 50).totalElements()).isEqualTo(3);
	}

	@Test
	void archivedRoleLookupKeepsHistoryAndProtectsRevocationReasons() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, actor, today.minusDays(5));
		memberships.addFounder(club, person, today.minusDays(5));
		var term = terms.startFirstTerm(club, today.minusDays(5), actor);
		access.initializeRoles(club);
		access.assignFounder(club, actor, today.minusDays(5), term.endOn());
		var role = creates.create(club, actor, new CreateRoleRequest("Cố vấn đã kết thúc", "blue", 3, "CLUB", List.of("MEM-01")));
		var assigned = service.assign(club, actor, new CreatePositionRequest(person, "CUSTOM", role.id(), club, today.minusDays(3), term.endOn()));
		service.revoke(club, actor, assigned.id(), new RevokePositionRequest("Lý do chỉ người có quyền được xem", today, assigned.version()));
		roles.archive(club, actor, role.id(), role.version());
		var admin = queries.list(club, actor, role.id(), null, null, null, null, null, "ENDED", 0, 50);
		assertThat(admin.content()).singleElement().satisfies(item -> assertThat(item.revokeReason()).isEqualTo("Lý do chỉ người có quyền được xem"));
		var own = queries.list(club, person, role.id(), null, null, null, null, null, "ENDED", 0, 50);
		assertThat(own.content()).singleElement().satisfies(item -> {
			assertThat(item.roleRef().name()).isEqualTo("Cố vấn đã kết thúc");
			assertThat(item.revokeReason()).isNull();
		});
		jdbc.update("update term set status = 'CLOSED' where id = ?", term.id());
		assertThat(queries.list(club, person, role.id(), term.id(), null, null, null, null, "CURRENT", 0, 50).content())
			.singleElement().satisfies(item -> assertThat(item.id()).isEqualTo(assigned.id()));
	}

	@Test
	void roleLookupRejectsMissingAndForeignRolesAndSupportsEmptyRoles() {
		var f = fixture();
		var foreign = fixture();
		for (UUID role : List.of(UUID.randomUUID(), foreign.role())) {
			assertThatThrownBy(() -> queries.list(f.club(), f.actor(), role, null, null, null, null, null, "CURRENT", 0, 50))
				.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ROLE_NOT_FOUND);
		}
		assertThat(queries.list(f.club(), f.actor(), f.role(), null, null, null, null, null, "CURRENT", 0, 50).totalElements()).isZero();
		assertThatThrownBy(() -> queries.list(f.club(), UUID.randomUUID(), f.role(), null, null, null, null, null, "CURRENT", 0, 50))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER);
	}

	@Test
	void assignmentRejectsDuplicatesAndCanceledUpcomingPositionDisappears() {
		var f = fixture();
		var request = request(f, f.today().plusDays(2));
		var assigned = service.assign(f.club(), f.actor(), request);
		assertThat(assigned.status()).isEqualTo("UPCOMING");
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request)).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ALREADY_HOLDS);
		service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Hủy phân công sắp tới", f.today(), assigned.version()));
		assertThat(queries.list(f.club(), f.actor(), null, null, null, null, f.other(), null, "ALL", 0, 50).content()).isEmpty();
		assertThat(history.list(f.club(), f.actor(), null, null, f.other(), null, null, 0, 20).content())
			.extracting(change -> change.kind()).containsExactly("REVOKE_ROLE", "GRANT_ROLE", "JOIN");
	}

	@Test
	void scheduledRevocationKeepsCurrentRightsAndRejectsStaleVersion() {
		var f = fixture();
		var assigned = service.assign(f.club(), f.actor(), request(f, f.today()));
		var revoked = service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Bàn giao tuần tới", f.today().plusDays(7), assigned.version()));
		assertThat(revoked.status()).isEqualTo("ACTIVE");
		assertThat(revoked.endOn()).isEqualTo(f.today().plusDays(6));
		assertThat(revoked.allowedActions()).isEmpty();
		assertThatThrownBy(() -> service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Yêu cầu đã lỗi thời", f.today(), assigned.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
		assertThat(access.accessOf(f.club(), f.other()).permissionCodes()).contains("MEM-01");
	}

	@Test
	void endedRoleAndHistoryKeepNamesAfterRoleRename() {
		var f = fixture();
		var assigned = service.assign(f.club(), f.actor(), request(f, f.today()));
		service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Kết thúc phân công", f.today(), assigned.version()));
		roles.update(f.club(), f.actor(), f.role(), new UpdateRoleRequest("Tên thay đổi", "blue", 3, List.of("MEM-01"), 0L));
		var journal = history.list(f.club(), f.actor(), null, "GRANT_ROLE", f.other(), null, null, 0, 20);
		assertThat(journal.content()).singleElement().satisfies(entry -> assertThat(entry.after()).contains("Cố vấn"));
		assertThat(jdbc.queryForObject("select assignment_snapshot from position_assignment where id = ?", String.class, assigned.id())).contains("Cố vấn");
	}

	@Test
	void revocationHistoryKeepsThePersonNameAtRevocationTime() {
		var f = fixture();
		jdbc.update("insert into account (id, email, full_name, password_hash, status, account_type, created_at, updated_at, version) values (?, ?, ?, ?, 'ACTIVE', 'USER', current_timestamp, current_timestamp, 0)",
			f.other(), f.other() + "@example.test", "Tên khi nhận chức", "unusedTestHash");
		var assigned = service.assign(f.club(), f.actor(), request(f, f.today()));
		jdbc.update("update account set full_name = 'Tên khi thu hồi' where id = ?", f.other());
		service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Kết thúc phân công", f.today(), assigned.version()));
		jdbc.update("update account set full_name = 'Tên sau khi thu hồi' where id = ?", f.other());
		assertThat(history.list(f.club(), f.actor(), null, "REVOKE_ROLE", f.other(), null, null, 0, 20).content()).singleElement()
			.satisfies(entry -> assertThat(entry.person().fullName()).isEqualTo("Tên khi thu hồi"));
	}

	@Test
	void inactiveOrForeignMemberAndPermissionCeilingCannotReceiveRole() {
		var f = fixture();
		jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), f.other());
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request(f, f.today()))).isInstanceOf(BusinessException.class);
		jdbc.update("update membership set status = 'ACTIVE' where club_id = ? and account_id = ?", f.club(), f.other());
		jdbc.update("update org_role_permission set enabled = false where role_id in (select id from org_club_role where club_id = ? and template_key = 'PRESIDENT') and permission_code = 'MEM-01'", f.club());
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request(f, f.today()))).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
	}

	@Test
	void termStateChecksRunBeforeAssignmentAndHistoryRequiresPermission() {
		var f = fixture();
		jdbc.update("update term set status = 'HANDING_OVER' where id = ?", f.term().id());
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request(f, f.today()))).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.HANDOVER_IN_PROGRESS);
		assertThatThrownBy(() -> history.list(f.club(), f.other(), null, null, null, null, null, 0, 20)).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
	}

	@Test
	void departmentLeadershipRequiresMainDepartmentAndStopsWhenItChanges() {
		var f = fixture();
		var department = departments.saveAndFlush(com.clubee.server.modules.org.entity.Department.create(f.club(), f.term().id(), "Ban thử nghiệm", ""));
		var request = new CreatePositionRequest(f.other(), "DEPARTMENT_HEAD", null, department.getId(), f.today(), f.term().endOn());
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request)).isInstanceOf(BusinessException.class);
		jdbc.update("update membership set main_department_id = ? where club_id = ? and account_id = ?", department.getId(), f.club(), f.other());
		var assigned = service.assign(f.club(), f.actor(), request);
		assertThat(assigned.status()).isEqualTo("ACTIVE");
		jdbc.update("update membership set main_department_id = null where club_id = ? and account_id = ?", f.club(), f.other());
		assertThat(queries.list(f.club(), f.actor(), null, null, "DEPARTMENT", department.getId(), f.other(), null, "CURRENT", 0, 50).content()).isEmpty();
	}

	@Test
	void lastGovernanceHolderCannotBeRevokedAndMutationRollsBack() {
		var f = fixture();
		var role = creates.create(f.club(), f.actor(), new CreateRoleRequest("Điều hành", "blue", 3, "CLUB", List.of("ORG-04", "ORG-06", "ORG-11")));
		var assigned = service.assign(f.club(), f.actor(), new CreatePositionRequest(f.other(), "CUSTOM", role.id(), f.club(), f.today(), f.term().endOn()));
		jdbc.update("update org_role_permission set enabled = false where role_id in (select id from org_club_role where club_id = ? and template_key = 'PRESIDENT') and permission_code = 'ORG-11'", f.club());
		assertThatThrownBy(() -> service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Kết thúc phân công", f.today(), assigned.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.LAST_PRESIDENT);
		assertThat(jdbc.queryForObject("select revoked_at is null from position_assignment where id = ?", Boolean.class, assigned.id())).isTrue();
	}

	@Test
	void concurrentAssignmentsSerializeAndOnlyOneIsCreated() throws Exception {
		var f = fixture();
		var gate = new java.util.concurrent.CountDownLatch(1);
		try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
			java.util.concurrent.Callable<String> assign = () -> {
				gate.await();
				try { service.assign(f.club(), f.actor(), request(f, f.today())); return "CREATED"; }
				catch (BusinessException error) { return error.getErrorCode().name(); }
			};
			var first = executor.submit(assign);
			var second = executor.submit(assign);
			gate.countDown();
			assertThat(List.of(first.get(30, java.util.concurrent.TimeUnit.SECONDS), second.get(30, java.util.concurrent.TimeUnit.SECONDS)))
				.containsExactlyInAnyOrder("CREATED", "ALREADY_HOLDS");
		}
	}

	@Test
	void auditFailureRollsBackAssignment() {
		var f = fixture();
		AuditLog target = AopTestUtils.getUltimateTargetObject(audit);
		doThrow(new IllegalStateException("Audit unavailable")).when(target).record(any());
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request(f, f.today()))).isInstanceOf(IllegalStateException.class);
		assertThat(jdbc.queryForObject("select count(*) from position_assignment where club_id = ? and account_id = ?", Integer.class, f.club(), f.other())).isZero();
	}

	private CreatePositionRequest request(Fixture f, LocalDate start) {
		return new CreatePositionRequest(f.other(), "CUSTOM", f.role(), f.club(), start, f.term().endOn());
	}

	private Fixture fixture() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID other = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, actor, today);
		memberships.addFounder(club, other, today);
		var term = terms.startFirstTerm(club, today, actor);
		access.initializeRoles(club);
		access.assignFounder(club, actor, today, term.endOn());
		var role = creates.create(club, actor, new CreateRoleRequest("Cố vấn", "blue", 3, "CLUB", List.of("MEM-01")));
		return new Fixture(club, actor, other, term, role.id(), today);
	}

	private record Fixture(UUID club, UUID actor, UUID other, TermView term, UUID role, LocalDate today) {
	}
}
