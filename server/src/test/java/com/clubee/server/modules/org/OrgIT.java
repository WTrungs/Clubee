package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult.Status;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.PositionView;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class OrgIT {

	@Autowired
	private ClubAccess clubAccess;

	@Autowired
	private MembershipProvisioning membershipProvisioning;

	@Autowired
	private TermApi termApi;

	@Autowired
	private Clock clock;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private ClubRoleRepository clubRoles;

	@Autowired
	private PositionAssignmentRepository positions;

	@Autowired
	private ClubRolePermissionRepository rolePermissions;

	@Autowired
	private ClubPermissionQuery clubPermissionQuery;

	@Autowired
	private RoleManagementService roleManagementService;

	@Test
	void createsCustomRoleAndAuditInDatabase() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		membershipProvisioning.addFounder(club, person, today);
		TermView term = termApi.startFirstTerm(club, today, person);
		clubAccess.initializeRoles(club);
		clubAccess.assignFounder(club, person, today, term.endOn());
		var result = roleManagementService.create(club, person,
			new CreateRoleRequest("Cố vấn", "blue", 3, "CLUB", List.of("MEM-01")));
		assertThat(clubRoles.findByClubIdAndIdIn(club, Set.of(result.id()))).hasSize(1);
		assertThat(rolePermissions.findByRoleIdIn(Set.of(result.id()))).extracting(ClubRolePermission::getPermissionCode)
			.containsExactly("MEM-01");
		assertThat(jdbcTemplate.queryForObject("select count(*) from audit_log where object_id = cast(? as text) and action = ?",
			Integer.class, result.id(), "CREATE_ROLE")).isEqualTo(1);
	}

	@Test
	void storedRolesGivePermissionSourcesForActiveMember() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		membershipProvisioning.addFounder(club, person, today);
		TermView term = termApi.startFirstTerm(club, today, person);
		ClubRole first = clubRoles.saveAndFlush(ClubRole.custom(club, "Sửa role", 3, ScopeType.CLUB, "blue", person));
		ClubRole second = clubRoles.saveAndFlush(ClubRole.custom(club, "Gán role", 3, ScopeType.CLUB, "green", person));
		rolePermissions.save(ClubRolePermission.of(first.getId(), "ORG-06"));
		rolePermissions.save(ClubRolePermission.of(second.getId(), "ORG-11"));
		positions.saveAndFlush(PositionAssignment.customStanding(club, person, first, ScopeType.CLUB, club, today, term.endOn(), person, term.id()));
		positions.saveAndFlush(PositionAssignment.customStanding(club, person, second, ScopeType.CLUB, club, today, term.endOn(), person, term.id()));

		var result = clubPermissionQuery.permissionsOf(club, person);
		assertThat(result.status()).isEqualTo(Status.RESOLVED);
		assertThat(result.roleIdsByPermission()).containsEntry("ORG-06", Set.of(first.getId()))
			.containsEntry("ORG-11", Set.of(second.getId()));
		assertThat(clubPermissionQuery.permissionsOf(UUID.randomUUID(), person).roleIdsByPermission()).isEmpty();
	}

	@Test
	void presidentPermissionsComeFromStoredRoleWithoutLedger() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		membershipProvisioning.addFounder(club, person, today);
		TermView term = termApi.startFirstTerm(club, today, person);
		clubAccess.initializeRoles(club);
		clubAccess.assignFounder(club, person, today, term.endOn());
		UUID role = clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(club, PositionRole.PRESIDENT).orElseThrow().getId();
		var result = clubPermissionQuery.permissionsOf(club, person);
		assertThat(result.status()).isEqualTo(Status.RESOLVED);
		assertThat(result.roleIdsByPermission()).containsEntry("ORG-06", Set.of(role)).containsEntry("ORG-11", Set.of(role))
			.doesNotContainKeys("FIN-02", "FIN-03");
	}

	@Test
	void customPositionsPersistWithRoleAndScope() {
		UUID clubId = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		UUID department = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		membershipProvisioning.addFounder(clubId, person, today);
		TermView term = termApi.startFirstTerm(clubId, today, person);
		ClubRole clubRole = clubRoles.saveAndFlush(ClubRole.custom(clubId, "Điều phối", 3, ScopeType.CLUB, "blue", person));
		ClubRole departmentRole = clubRoles.saveAndFlush(ClubRole.custom(clubId, "Hậu cần", 3, ScopeType.DEPARTMENT, "green", person));
		PositionAssignment first = positions.saveAndFlush(PositionAssignment.customStanding(clubId, person, clubRole,
			ScopeType.CLUB, clubId, today, term.endOn(), person, term.id()));
		PositionAssignment second = positions.saveAndFlush(PositionAssignment.customStanding(clubId, person, departmentRole,
			ScopeType.DEPARTMENT, department, today, term.endOn(), person, term.id()));

		assertThat(jdbcTemplate.queryForObject("SELECT club_role_id FROM position_assignment WHERE id = ?", UUID.class, first.getId())).isEqualTo(clubRole.getId());
		assertThat(jdbcTemplate.queryForObject("SELECT scope_id FROM position_assignment WHERE id = ?", UUID.class, second.getId())).isEqualTo(department);
		assertThat(clubAccess.accessOf(clubId, person).positionTitles()).containsExactlyInAnyOrder("Điều phối", "Hậu cần");
		assertThat(clubAccess.accessOf(clubId, person).clubPermissions()).isEmpty();
		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE position_assignment SET scope_type = 'EVENT' WHERE id = ?", first.getId()))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE position_assignment SET scope_id = ? WHERE id = ?", UUID.randomUUID(), first.getId()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void customRolesCanCoexistAndRetainCreator() {
		UUID clubId = UUID.randomUUID();
		UUID creator = UUID.randomUUID();
		ClubRole first = clubRoles.saveAndFlush(ClubRole.custom(clubId, "Điều phối", 3, ScopeType.CLUB, "blue", creator));
		ClubRole second = clubRoles.saveAndFlush(ClubRole.custom(clubId, "Hậu cần", 3, ScopeType.DEPARTMENT, "green", creator));

		assertThat(first.getId()).isNotEqualTo(second.getId());
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM org_club_role WHERE club_id = ? AND template_key IS NULL AND created_by = ?", Long.class, clubId, creator)).isEqualTo(2);
	}

	@Test
	void archivedTemplateCanBeReplacedWithoutLosingHistory() {
		UUID clubId = UUID.randomUUID();
		UUID otherClubId = UUID.randomUUID();
		clubAccess.initializeRoles(clubId);
		clubAccess.initializeRoles(otherClubId);
		PositionView oldPosition = clubAccess.assignFounder(clubId, UUID.randomUUID(), LocalDate.now(clock), null);
		ClubRole oldRole = clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, PositionRole.PRESIDENT).orElseThrow();
		UUID otherRole = clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(otherClubId, PositionRole.PRESIDENT).orElseThrow().getId();
		Long oldPermissionCount = jdbcTemplate.queryForObject("SELECT count(*) FROM org_role_permission WHERE role_id = ?", Long.class, oldRole.getId());

		assertThatThrownBy(() -> clubRoles.saveAndFlush(ClubRole.template(clubId, PositionRole.PRESIDENT, 1, ScopeType.CLUB, "navy")))
			.isInstanceOf(DataIntegrityViolationException.class);
		oldRole.archive(Instant.now(clock));
		clubRoles.saveAndFlush(oldRole);
		assertThat(clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, PositionRole.PRESIDENT)).isEmpty();
		assertThatThrownBy(() -> clubAccess.assignFounder(clubId, UUID.randomUUID(), LocalDate.now(clock), null))
			.isInstanceOf(IllegalStateException.class);

		ClubRole replacement = clubRoles.saveAndFlush(ClubRole.template(clubId, PositionRole.PRESIDENT, 1, ScopeType.CLUB, "navy"));
		PositionView newPosition = clubAccess.assignFounder(clubId, UUID.randomUUID(), LocalDate.now(clock), null);
		assertThat(replacement.getId()).isNotEqualTo(oldRole.getId());
		assertThat(jdbcTemplate.queryForObject("SELECT club_role_id FROM position_assignment WHERE id = ?", UUID.class, oldPosition.id())).isEqualTo(oldRole.getId());
		assertThat(jdbcTemplate.queryForObject("SELECT club_role_id FROM position_assignment WHERE id = ?", UUID.class, newPosition.id())).isEqualTo(replacement.getId());
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM org_role_permission WHERE role_id = ?", Long.class, oldRole.getId())).isEqualTo(oldPermissionCount).isPositive();
		assertThat(clubRoles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(otherClubId, PositionRole.PRESIDENT)).map(ClubRole::getId).contains(otherRole);
	}

	@Test
	void roleTemplatesAreCopiedIndependentlyForEachClub() {
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		clubAccess.initializeRoles(first);
		clubAccess.initializeRoles(second);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM org_club_role WHERE club_id = ?", Long.class, first))
			.isEqualTo(7);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM org_club_role WHERE club_id = ?", Long.class, second))
			.isEqualTo(7);
		jdbcTemplate.update("UPDATE org_club_role SET name = 'Mới' WHERE club_id = ? AND template_key = 'PRESIDENT'", first);
		assertThat(jdbcTemplate.queryForObject("SELECT name FROM org_club_role WHERE club_id = ? AND template_key = 'PRESIDENT'", String.class, second))
			.isEqualTo("Chủ nhiệm");
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM org_role_permission p JOIN org_club_role r ON p.role_id = r.id WHERE r.club_id = ? AND r.template_key = 'PRESIDENT' AND p.permission_code IN ('FIN-02', 'FIN-03')", Long.class, first))
			.isZero();
	}

	@Test
	void founderBecomesPresidentWithBoardPermissions() {
		UUID clubId = UUID.randomUUID();
		UUID founderId = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		membershipProvisioning.addFounder(clubId, founderId, today);
		TermView term = termApi.startFirstTerm(clubId, today, founderId);
		clubAccess.initializeRoles(clubId);

		PositionView president = clubAccess.assignFounder(clubId, founderId, today, term.endOn());
		AccessView access = clubAccess.accessOf(clubId, founderId);

		assertThat(president.role()).isEqualTo(PositionRole.PRESIDENT);
		assertThat(access.positionTitles()).containsExactly("Chủ nhiệm");
		assertThat(access.can(PermissionKey.CONFIGURE_CLUB)).isTrue();
		assertThat(access.can(PermissionKey.EDIT_PERMISSIONS)).isTrue();
		assertThat(access.can(PermissionKey.RECORD_LEDGER)).isFalse();
	}

	@Test
	void accessIsLimitedToTheHoldersClub() {
		UUID clubId = UUID.randomUUID();
		UUID otherClubId = UUID.randomUUID();
		UUID founderId = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		membershipProvisioning.addFounder(clubId, founderId, today);
		TermView term = termApi.startFirstTerm(clubId, today, founderId);
		clubAccess.initializeRoles(clubId);
		clubAccess.assignFounder(clubId, founderId, today, term.endOn());

		assertThat(clubAccess.accessOf(otherClubId, founderId)).isEqualTo(AccessView.NONE);
		assertThat(clubAccess.accessOf(clubId, UUID.randomUUID())).isEqualTo(AccessView.NONE);
	}

	@Test
	void revokedOrLeftHolderLosesAccess() {
		UUID clubId = UUID.randomUUID();
		UUID founderId = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		MembershipView membership = membershipProvisioning.addFounder(clubId, founderId, today);
		TermView term = termApi.startFirstTerm(clubId, today, founderId);
		clubAccess.initializeRoles(clubId);
		PositionView president = clubAccess.assignFounder(clubId, founderId, today, term.endOn());

		jdbcTemplate.update("UPDATE position_assignment SET revoked_at = now() WHERE id = ?", president.id());

		assertThat(clubAccess.accessOf(clubId, founderId)).isEqualTo(AccessView.NONE);

		jdbcTemplate.update("UPDATE position_assignment SET revoked_at = NULL WHERE id = ?", president.id());
		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE id = ?", today,
			membership.id());

		assertThat(clubAccess.accessOf(clubId, founderId)).isEqualTo(AccessView.NONE);
	}

	@Test
	void constraintsRejectUnknownRoleAndReasonWithoutRevocation() {
		UUID clubId = UUID.randomUUID();
		clubAccess.initializeRoles(clubId);
		PositionView president = clubAccess.assignFounder(clubId, UUID.randomUUID(), LocalDate.now(clock), null);

		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE position_assignment SET role = 'MEMBER' WHERE id = ?",
			president.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
			"UPDATE position_assignment SET revoke_reason = 'Lý do' WHERE id = ?", president.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

}
