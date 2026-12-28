package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.org.api.ClubAccess;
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
class RoleMigrationIT {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ClubAccess clubAccess;

	@Test
	void migratesExistingClubAndPreservesPositionHistory() {
		String schema = "org_migration_" + UUID.randomUUID().toString().replace("-", "");
		Flyway.configure().dataSource(dataSource).schemas(schema).target("30").load().migrate();
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		UUID position = UUID.randomUUID();
		jdbc.update("INSERT INTO " + schema + ".club (id,name,short_name,field,description,founded_on,rules,collects_student_id,status,search_name,search_directory,created_at,updated_at,version) VALUES (?, 'CLB', 'CLB', 'Lĩnh vực', 'Mô tả', CURRENT_DATE, '', false, 'ACTIVE', 'clb', 'clb', now(), now(), 0)", club);
		jdbc.update("INSERT INTO " + schema + ".position_assignment (id,club_id,account_id,role,scope_type,scope_id,start_on,end_on,assigned_by,created_at,updated_at,version) VALUES (?, ?, ?, 'PRESIDENT', 'CLUB', ?, CURRENT_DATE, CURRENT_DATE, ?, now(), now(), 0)", position, club, person, club, person);
		Flyway.configure().dataSource(dataSource).schemas(schema).target("33").load().migrate();
		var rolesBefore = jdbc.queryForList("SELECT * FROM " + schema + ".org_club_role WHERE club_id = ? ORDER BY id", club);
		var permissionsBefore = jdbc.queryForList("SELECT p.* FROM " + schema + ".org_role_permission p JOIN " + schema + ".org_club_role r ON r.id = p.role_id WHERE r.club_id = ? ORDER BY p.id", club);
		UUID roleBefore = jdbc.queryForObject("SELECT club_role_id FROM " + schema + ".position_assignment WHERE id = ?", UUID.class, position);
		Flyway.configure().dataSource(dataSource).schemas(schema).target("34").load().migrate();
		var positionBefore = jdbc.queryForMap("SELECT * FROM " + schema + ".position_assignment WHERE id = ?", position);
		Flyway.configure().dataSource(dataSource).schemas(schema).load().migrate();
		assertThat(jdbc.queryForMap("SELECT * FROM " + schema + ".position_assignment WHERE id = ?", position))
			.containsAllEntriesOf(positionBefore);
		var rolesAfter = jdbc.queryForList("SELECT id, club_id, template_key, name, role_level, scope_type, color, created_at, updated_at, version FROM " + schema + ".org_club_role WHERE club_id = ? AND template_key IS DISTINCT FROM 'JUDGE' ORDER BY id", club);
		var permissionsAfter = jdbc.queryForList("SELECT p.id, p.role_id, p.permission_code, p.created_at, p.updated_at, p.version FROM " + schema + ".org_role_permission p JOIN " + schema + ".org_club_role r ON r.id = p.role_id WHERE r.club_id = ? AND r.template_key IS DISTINCT FROM 'JUDGE' ORDER BY p.id", club);
		assertThat(rolesAfter).isEqualTo(rolesBefore);
		assertThat(permissionsAfter).isEqualTo(permissionsBefore);
		assertThat(jdbc.queryForObject("SELECT club_role_id FROM " + schema + ".position_assignment WHERE id = ?", UUID.class, position)).isEqualTo(roleBefore);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".org_club_role WHERE club_id = ? AND (archived_at IS NOT NULL OR created_by IS NOT NULL)", Long.class, club)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".org_club_role WHERE club_id = ?", Long.class, club)).isEqualTo(8);
		assertThat(jdbc.queryForObject("SELECT r.template_key FROM " + schema + ".position_assignment p JOIN " + schema + ".org_club_role r ON p.club_role_id = r.id WHERE p.id = ?", String.class, position)).isEqualTo("PRESIDENT");
		UUID newClub = UUID.randomUUID();
		clubAccess.initializeRoles(newClub);
		var migrated = jdbc.queryForList("SELECT r.template_key, r.name, r.role_level, r.scope_type, r.color, p.permission_code FROM " + schema + ".org_club_role r JOIN " + schema + ".org_role_permission p ON p.role_id = r.id WHERE r.club_id = ? ORDER BY r.template_key, p.permission_code", club);
		var created = jdbc.queryForList("SELECT r.template_key, r.name, r.role_level, r.scope_type, r.color, p.permission_code FROM org_club_role r JOIN org_role_permission p ON p.role_id = r.id WHERE r.club_id = ? ORDER BY r.template_key, p.permission_code", newClub);
		assertThat(migrated).isEqualTo(created);
	}

}
