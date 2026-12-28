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
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.PermissionGroupRequest;
import com.clubee.server.modules.org.dto.UpdateRoleRequest;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.org.service.PermissionGroupService;
import com.clubee.server.modules.org.service.RoleLifecycleService;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.org.service.OrgPermissionViewService;
import com.clubee.server.modules.org.api.AuditLog;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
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
class RoleLifecycleIT {
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired ClubRoleRepository roles;
	@Autowired ClubRolePermissionRepository permissions;
	@Autowired PositionAssignmentRepository positions;
	@Autowired RoleManagementService creates;
	@Autowired RoleLifecycleService lifecycle;
	@Autowired PermissionGroupService groups;
	@Autowired OrgPermissionViewService views;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;
	@MockitoSpyBean AuditLog audit;

	@Test
	void permissionOnlyUpdateAdvancesVersionRejectsStaleWriteAndKeepsDisabledRows() {
		var f = fixture();
		var role = creates.create(f.club(), f.actor(), request("Cố vấn", List.of("MEM-01")));
		var updated = lifecycle.update(f.club(), f.actor(), role.id(), update(role.name(), List.of("MEM-01", "TASK-01"), role.version()));
		assertThat(updated.version()).isGreaterThan(role.version());
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), update(role.name(), List.of("MEM-01"), role.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
		lifecycle.update(f.club(), f.actor(), role.id(), update(role.name(), List.of("TASK-01"), updated.version()));
		assertThat(permissions.findByRoleIdIn(List.of(role.id()))).extracting(ClubRolePermission::getPermissionCode).containsExactly("TASK-01");
		assertThat(jdbc.queryForObject("select count(*) from org_role_permission where role_id = ? and permission_code = 'MEM-01' and enabled = false", Integer.class, role.id())).isEqualTo(1);
	}

	@Test
	void ownRoleCannotLosePermissionAndFutureHolderBlocksArchiveUntilCanceled() {
		var f = fixture();
		var role = creates.create(f.club(), f.actor(), request("Cố vấn", List.of("MEM-01")));
		positions.saveAndFlush(PositionAssignment.customStanding(f.club(), f.actor(), roleEntity(f.club(), role.id()), ScopeType.CLUB,
			f.club(), f.term().startOn(), f.term().endOn(), f.actor(), f.term().id()));
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), update(role.name(), List.of(), role.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.OWN_ROLE);
		var futureRole = creates.create(f.club(), f.actor(), request("Sắp nhận", List.of("MEM-01")));
		var position = PositionAssignment.customStanding(f.club(), f.actor(), roleEntity(f.club(), futureRole.id()), ScopeType.CLUB,
			f.club(), f.term().startOn().plusDays(1), f.term().endOn(), f.actor(), f.term().id());
		position = positions.saveAndFlush(position);
		assertThatThrownBy(() -> lifecycle.archive(f.club(), f.actor(), futureRole.id(), futureRole.version()))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ROLE_IN_USE);
		position.revoke(f.term().startOn(), Instant.now(clock), "Hủy trước khi nhận chức");
		positions.saveAndFlush(position);
		lifecycle.archive(f.club(), f.actor(), futureRole.id(), futureRole.version());
		assertThat(jdbc.queryForObject("select archived_at is not null from org_club_role where id = ?", Boolean.class, futureRole.id())).isTrue();
	}

	@Test
	void changingLastGovernanceRoleRollsBackEvenWhenActorHasEditAuthority() {
		var f = fixture();
		UUID other = UUID.randomUUID();
		memberships.addFounder(f.club(), other, f.term().startOn());
		var role = creates.create(f.club(), f.actor(), request("Điều hành", List.of("ORG-04", "ORG-06", "ORG-11")));
		positions.saveAndFlush(PositionAssignment.customStanding(f.club(), other, roleEntity(f.club(), role.id()), ScopeType.CLUB,
			f.club(), f.term().startOn(), f.term().endOn(), f.actor(), f.term().id()));
		var president = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.PRESIDENT).orElseThrow();
		jdbc.update("update org_role_permission set enabled = false where role_id = ? and permission_code = 'ORG-11'", president.getId());
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), update(role.name(), List.of("ORG-04", "ORG-11"), role.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.LAST_ROLE_ADMIN);
		assertThat(permissions.findByRoleIdIn(List.of(role.id()))).extracting(ClubRolePermission::getPermissionCode).contains("ORG-06");
		assertThat(roleEntity(f.club(), role.id()).getVersion()).isEqualTo(role.version());
	}

	@Test
	void groupChangesAndArchivingDoNotAlterRolesCreatedFromTheirCodes() {
		var f = fixture();
		var group = groups.create(f.club(), f.actor(), new PermissionGroupRequest("Nhóm xem", List.of("MEM-01"), null));
		var role = creates.create(f.club(), f.actor(), request("Role từ nhóm", group.permissions()));
		var changed = groups.update(f.club(), f.actor(), group.id(), new PermissionGroupRequest(group.name(), List.of("TASK-01"), group.version()));
		groups.archive(f.club(), f.actor(), group.id(), changed.version());
		assertThat(groups.list(f.club(), f.actor())).isEmpty();
		assertThat(permissions.findByRoleIdIn(List.of(role.id()))).extracting(ClubRolePermission::getPermissionCode).containsExactly("MEM-01");
		assertThat(views.catalog().permissions()).hasSize(107);
		assertThat(views.catalog().modules()).hasSize(14);
		assertThat(views.effective(f.club(), f.actor(), null).permissions()).anyMatch(grant -> grant.code().equals("ORG-06"));
	}

	@Test
	void restoresMissingTemplateWithNewIdentityAndRejectsNameCollision() {
		var f = fixture();
		var old = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.DEPARTMENT_HEAD).orElseThrow();
		lifecycle.archive(f.club(), f.actor(), old.getId(), old.getVersion());
		var collision = creates.create(f.club(), f.actor(), request("Trưởng ban", List.of("MEM-01")));
		assertThatThrownBy(() -> lifecycle.restore(f.club(), f.actor())).isInstanceOf(BusinessException.class);
		lifecycle.archive(f.club(), f.actor(), collision.id(), collision.version());
		lifecycle.restore(f.club(), f.actor());
		assertThat(roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.DEPARTMENT_HEAD).orElseThrow().getId()).isNotEqualTo(old.getId());
		assertThat(jdbc.queryForObject("select archived_at is not null from org_club_role where id = ?", Boolean.class, old.getId())).isTrue();
	}

	@Test
	void failedAuditRollsBackPermissionUpdateAndVersion() {
		var f = fixture();
		var role = creates.create(f.club(), f.actor(), request("Cố vấn", List.of("MEM-01")));
		AuditLog target = AopTestUtils.getUltimateTargetObject(audit);
		doThrow(new IllegalStateException("Audit unavailable")).when(target).record(any());
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), new UpdateRoleRequest("Tên mới", "blue", 3, List.of("TASK-01"), role.version(), "DEPARTMENT", LocalDate.now(clock), LocalDate.now(clock).plusDays(1))))
			.isInstanceOf(IllegalStateException.class);
		assertThat(roleEntity(f.club(), role.id()).getName()).isEqualTo(role.name());
		assertThat(roleEntity(f.club(), role.id()).getScopeType()).isEqualTo(ScopeType.CLUB);
		assertThat(roleEntity(f.club(), role.id()).getValidFrom()).isNull();
		assertThat(roleEntity(f.club(), role.id()).getValidUntil()).isNull();
		assertThat(roleEntity(f.club(), role.id()).getVersion()).isEqualTo(role.version());
		assertThat(permissions.findByRoleIdIn(List.of(role.id()))).extracting(ClubRolePermission::getPermissionCode).containsExactly("MEM-01");
	}

	@Test
	void rejectsPermissionCeilingMissingDependenciesAndHigherNewLevel() {
		var f = fixture();
		var role = creates.create(f.club(), f.actor(), request("Cố vấn", List.of("MEM-01")));
		for (var codes : List.of(List.of("MEM-01", "FIN-02"), List.of("MEM-01", "ORG-06"))) {
			assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), update(role.name(), codes, role.version())))
				.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		}
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), new UpdateRoleRequest(role.name(), "blue", 1, role.permissions(), role.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.LEVEL_TOO_HIGH);
	}

	@Test
	void roleWindowRevokesAndRestoresPermissionWithoutRewritingAssignment() {
		var f = fixture();
		var today = LocalDate.now(clock);
		var recipient = UUID.randomUUID();
		memberships.addFounder(f.club(), recipient, today);
		var role = creates.create(f.club(), f.actor(), new CreateRoleRequest("Windowed", "blue", 3, "CLUB", List.of("MEM-01"), null, today.minusDays(1)));
		var position = positions.saveAndFlush(PositionAssignment.customStanding(f.club(), recipient, roleEntity(f.club(), role.id()), ScopeType.CLUB,
			f.club(), today, f.term().endOn(), f.actor(), f.term().id()));
		assertThat(views.effective(f.club(), recipient, null).permissions()).noneMatch(grant -> grant.code().equals("MEM-01"));
		assertThat(access.can(f.club(), recipient, com.clubee.server.modules.org.api.Permission.MEM_01, com.clubee.server.modules.org.api.AccessScope.club())).isFalse();
		var widened = lifecycle.update(f.club(), f.actor(), role.id(), new UpdateRoleRequest(role.name(), "blue", 3, role.permissions(), role.version(), "CLUB", null, null));
		assertThat(widened.version()).isGreaterThan(role.version());
		assertThat(views.effective(f.club(), recipient, null).permissions()).anyMatch(grant -> grant.code().equals("MEM-01"));
		assertThat(access.can(f.club(), recipient, com.clubee.server.modules.org.api.Permission.MEM_01, com.clubee.server.modules.org.api.AccessScope.club())).isTrue();
		var unchanged = positions.findByClubId(f.club()).stream().filter(row -> row.getId().equals(position.getId())).findFirst().orElseThrow();
		assertThat(unchanged.getStartOn()).isEqualTo(today);
		assertThat(unchanged.getEndOn()).isEqualTo(f.term().endOn());
		assertThat(unchanged.getVersion()).isEqualTo(position.getVersion());
		unchanged.revoke(today.minusDays(1), Instant.now(clock), "Canceled assignment");
		positions.saveAndFlush(unchanged);
		lifecycle.update(f.club(), f.actor(), role.id(), new UpdateRoleRequest(role.name(), "blue", 3, role.permissions(), widened.version(), "CLUB", today.minusDays(30), null));
		assertThat(views.effective(f.club(), recipient, null).permissions()).noneMatch(grant -> grant.code().equals("MEM-01"));
	}

	@Test
	void scopeCanChangeOnlyAfterPendingAssignmentIsCanceledAndVersionIsCurrent() {
		var f = fixture();
		var today = LocalDate.now(clock);
		var role = creates.create(f.club(), f.actor(), request("Scoped", List.of("MEM-01")));
		var other = UUID.randomUUID();
		memberships.addFounder(f.club(), other, today);
		var position = positions.saveAndFlush(PositionAssignment.customStanding(f.club(), other, roleEntity(f.club(), role.id()), ScopeType.CLUB,
			f.club(), today.plusDays(2), f.term().endOn(), f.actor(), f.term().id()));
		var change = new UpdateRoleRequest(role.name(), "blue", 3, role.permissions(), role.version(), "DEPARTMENT", null, null);
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), change))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ROLE_IN_USE);
		position.revoke(today.plusDays(1), Instant.now(clock), "Canceled before start");
		positions.saveAndFlush(position);
		var updated = lifecycle.update(f.club(), f.actor(), role.id(), change);
		assertThat(updated.scopeType()).isEqualTo(ScopeType.DEPARTMENT);
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), change))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
		assertThat(positions.findByClubId(f.club()).stream().filter(row -> row.getId().equals(position.getId())).findFirst().orElseThrow().getScopeType()).isEqualTo(ScopeType.CLUB);
	}

	@Test
	void selfCannotReenableAnExpiredAssignedRoleByChangingItsWindow() {
		var f = fixture();
		var today = LocalDate.now(clock);
		var role = creates.create(f.club(), f.actor(), new CreateRoleRequest("Expired own role", "blue", 3, "CLUB", List.of("MEM-01"), null, today.minusDays(1)));
		positions.saveAndFlush(PositionAssignment.customStanding(f.club(), f.actor(), roleEntity(f.club(), role.id()), ScopeType.CLUB,
			f.club(), today, f.term().endOn(), f.actor(), f.term().id()));
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), role.id(), new UpdateRoleRequest(role.name(), "blue", 3, role.permissions(), role.version(), "CLUB", null, null)))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.OWN_ROLE);
		assertThat(roleEntity(f.club(), role.id()).getValidUntil()).isEqualTo(today.minusDays(1));
	}

	@Test
	void reversedDatesAndTemplateScopeChangesAreRejectedWithoutChangingVersion() {
		var f = fixture();
		var today = LocalDate.now(clock);
		assertThatThrownBy(() -> creates.create(f.club(), f.actor(), new CreateRoleRequest("Reversed", "blue", 3, "CLUB", List.of("MEM-01"), today, today.minusDays(1))))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		var template = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.DEPARTMENT_HEAD).orElseThrow();
		assertThatThrownBy(() -> lifecycle.update(f.club(), f.actor(), template.getId(), new UpdateRoleRequest(template.getName(), template.getColor(), template.getLevel(), List.of(), template.getVersion(), "CLUB", null, null)))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ROLE_IN_USE);
		assertThat(roleEntity(f.club(), template.getId()).getScopeType()).isEqualTo(ScopeType.DEPARTMENT);
		assertThat(roleEntity(f.club(), template.getId()).getVersion()).isEqualTo(template.getVersion());
	}

	private ClubRole roleEntity(UUID club, UUID id) {
		return roles.findByClubIdAndIdInAndArchivedAtIsNull(club, List.of(id)).getFirst();
	}

	private CreateRoleRequest request(String name, List<String> codes) {
		return new CreateRoleRequest(name, "blue", 3, "CLUB", codes);
	}

	private UpdateRoleRequest update(String name, List<String> codes, long version) {
		return new UpdateRoleRequest(name, "blue", 3, codes, version);
	}

	private Fixture fixture() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, actor, today);
		var term = terms.startFirstTerm(club, today, actor);
		access.initializeRoles(club);
		access.assignFounder(club, actor, today, term.endOn());
		return new Fixture(club, actor, term);
	}

	private record Fixture(UUID club, UUID actor, TermView term) {
	}
}
