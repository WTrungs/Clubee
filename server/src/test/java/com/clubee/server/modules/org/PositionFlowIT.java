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
	void assignmentRejectsDuplicatesAndCanceledUpcomingPositionDisappears() {
		var f = fixture();
		var request = request(f, f.today().plusDays(2));
		var assigned = service.assign(f.club(), f.actor(), request);
		assertThat(assigned.status()).isEqualTo("UPCOMING");
		assertThatThrownBy(() -> service.assign(f.club(), f.actor(), request)).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ALREADY_HOLDS);
		service.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Hủy phân công sắp tới", f.today(), assigned.version()));
		assertThat(queries.list(f.club(), f.actor(), null, null, null, f.other(), null, "ALL", 0, 50).content()).isEmpty();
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
		assertThat(queries.list(f.club(), f.actor(), null, "DEPARTMENT", department.getId(), f.other(), null, "CURRENT", 0, 50).content()).isEmpty();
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
