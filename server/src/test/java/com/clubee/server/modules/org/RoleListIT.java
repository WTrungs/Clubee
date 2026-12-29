package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.org.service.RoleQueryService;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class RoleListIT {
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired Clock clock;
	@Autowired RoleQueryService queries;
	@Autowired com.clubee.server.modules.org.service.PositionQueryService positionQueries;
	@Autowired DepartmentRepository departments;
	@Autowired ClubRoleRepository roles;
	@Autowired PositionAssignmentRepository positions;
	@Autowired DataSource dataSource;
	@Autowired JdbcTemplate jdbc;

	@Test
	void listsStoredRolesAndDepartmentHoldersWithoutLeakingOtherClubs() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, person);
		access.initializeRoles(club);
		access.assignFounder(club, person, today, term.endOn());
		var department = departments.saveAndFlush(Department.create(club, term.id(), "Ban học tập", ""));
		var role = roles.saveAndFlush(ClubRole.custom(club, "Cố vấn học tập", 4, ScopeType.DEPARTMENT, "blue", person));
		positions.saveAndFlush(PositionAssignment.customStanding(club, person, role, ScopeType.DEPARTMENT,
			department.getId(), today, term.endOn(), person, term.id()));
		var result = queries.list(club, person);
		assertThat(result.seesAll()).isTrue();
		assertThat(result.roles()).hasSize(9);
		assertThat(result.roles()).anySatisfy(item -> {
			assertThat(item.templateKey()).isEqualTo("JUDGE");
			assertThat(item.scopeType()).isEqualTo(ScopeType.RECRUITMENT);
			assertThat(item.holderCount()).isZero();
		});
		assertThat(result.roles().stream().filter(item -> item.id().equals(role.getId())).findFirst().orElseThrow().holderCount()).isEqualTo(1);
		assertThat(result.roles().stream().filter(item -> item.id().equals(role.getId())).findFirst().orElseThrow().heldByMe()).isTrue();
		assertThat(departments.findByClubIdAndIdIn(UUID.randomUUID(), List.of(department.getId()))).isEmpty();
		department.close(today, "Đóng ban");
		departments.saveAndFlush(department);
		assertThat(departments.findByClubIdAndIdIn(club, List.of(department.getId())).getFirst().getStatus()).isEqualTo(DepartmentStatus.CLOSED);
		assertThat(queries.list(club, person).roles().stream().filter(item -> item.id().equals(role.getId()))
			.findFirst().orElseThrow().holderCount()).isZero();
	}

	@Test
	void holderCountCountsPeopleWhileRoleLookupPagesAssignmentsAcrossScopes() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, person);
		access.initializeRoles(club);
		access.assignFounder(club, person, today, term.endOn());
		var role = roles.saveAndFlush(ClubRole.custom(club, "Cố vấn các ban", 4, ScopeType.DEPARTMENT, "blue", person));
		for (int index = 0; index < 2; index++) {
			var department = departments.saveAndFlush(Department.create(club, term.id(), "Ban " + index, ""));
			positions.saveAndFlush(PositionAssignment.customStanding(club, person, role, ScopeType.DEPARTMENT,
				department.getId(), today.plusDays(index), term.endOn(), person, term.id()));
		}
		assertThat(queries.list(club, person).roles().stream().filter(item -> item.id().equals(role.getId())).findFirst().orElseThrow().holderCount()).isEqualTo(1);
		var first = positionQueries.list(club, person, role.getId(), null, null, null, null, null, "CURRENT", 0, 1);
		var second = positionQueries.list(club, person, role.getId(), null, null, null, null, null, "CURRENT", 1, 1);
		assertThat(first.totalElements()).isEqualTo(2);
		assertThat(first.totalPages()).isEqualTo(2);
		assertThat(first.content()).singleElement().satisfies(item -> assertThat(item.status()).isEqualTo("ACTIVE"));
		assertThat(second.content()).singleElement().satisfies(item -> assertThat(item.status()).isEqualTo("UPCOMING"));
	}

	@Test
	void migratesFromV35WithoutInventingDepartmentsOrChangingPositions() {
		String schema = "department_migration_" + UUID.randomUUID().toString().replace("-", "");
		Flyway.configure().dataSource(dataSource).schemas(schema).target("35").load().migrate();
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		UUID role = UUID.randomUUID();
		jdbc.update("INSERT INTO " + schema + ".org_club_role (id,club_id,template_key,name,role_level,scope_type,color,created_at,updated_at,version) VALUES (?,?,'PRESIDENT','Chủ nhiệm',1,'CLUB','navy',now(),now(),0)", role, club);
		jdbc.update("INSERT INTO " + schema + ".position_assignment (id,club_id,account_id,role,scope_type,scope_id,start_on,end_on,assigned_by,club_role_id,created_at,updated_at,version) VALUES (?, ?, ?, 'PRESIDENT', 'CLUB', ?, CURRENT_DATE, CURRENT_DATE, ?, ?, now(), now(), 0)", UUID.randomUUID(), club, person, club, person, role);
		var before = jdbc.queryForList("SELECT * FROM " + schema + ".position_assignment");
		Flyway.configure().dataSource(dataSource).schemas(schema).target("36").load().migrate();
		assertThat(jdbc.queryForList("SELECT * FROM " + schema + ".position_assignment")).isEqualTo(before);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".org_department", Integer.class)).isZero();
	}
}
