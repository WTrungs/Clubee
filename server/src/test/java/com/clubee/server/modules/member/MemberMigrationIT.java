package com.clubee.server.modules.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import java.time.LocalDate;
import java.util.Map;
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
class MemberMigrationIT {

	private static final LocalDate JOINED_ON = LocalDate.of(2026, 3, 1);

	private static final LocalDate LEFT_ON = LocalDate.of(2026, 6, 30);

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void upgradesMembershipsWrittenBeforeTheRosterModule() {
		String schema = "member_migration_" + UUID.randomUUID().toString().replace("-", "");
		Flyway.configure().dataSource(dataSource).schemas(schema).target("50").load().migrate();
		UUID club = UUID.randomUUID();
		UUID department = UUID.randomUUID();
		UUID account = UUID.randomUUID();
		jdbc.update("INSERT INTO " + schema + ".account (id, email, full_name, password_hash, status, account_type, "
			+ "created_at, updated_at, version) VALUES (?, 'an@example.test', 'Nguyễn Văn An', 'x', 'ACTIVE', 'USER', "
			+ "now(), now(), 0)", account);
		jdbc.update("INSERT INTO " + schema + ".org_department (id, club_id, term_id, name, description, status, "
			+ "created_at, updated_at, version) VALUES (?, ?, ?, 'Truyền thông', '', 'ACTIVE', now(), now(), 0)",
			department, club, UUID.randomUUID());
		UUID active = membership(schema, club, account, "ACTIVE", JOINED_ON, null, department);
		UUID former = membership(schema, club, UUID.randomUUID(), "LEFT", JOINED_ON, LEFT_ON, department);
		UUID rejected = membership(schema, club, UUID.randomUUID(), "LEFT", null, LEFT_ON, null);
		UUID pending = membership(schema, club, UUID.randomUUID(), "PENDING", null, null, null);

		Flyway.configure().dataSource(dataSource).schemas(schema).load().migrate();

		assertThat(jdbc.queryForObject("SELECT student_id FROM " + schema + ".account WHERE id = ?", String.class,
			account)).isNull();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema
			+ ".membership WHERE requested_at = created_at", Long.class)).isEqualTo(4);
		assertThat(exitKind(schema, rejected)).isEqualTo("REJECTED");
		assertThat(exitKind(schema, former)).isNull();
		assertThat(exitKind(schema, pending)).isNull();
		assertThat(stint(schema, active)).containsEntry("person_name", "Nguyễn Văn An")
			.containsEntry("department_name", "Truyền thông")
			.containsEntry("from_on", java.sql.Date.valueOf(JOINED_ON))
			.containsEntry("to_on", null);
		assertThat(stint(schema, former)).containsEntry("to_on", java.sql.Date.valueOf(LEFT_ON));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".membership_department_stint", Long.class))
			.isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".membership_status_change", Long.class))
			.isZero();
	}

	private UUID membership(String schema, UUID club, UUID account, String status, LocalDate joinedOn, LocalDate leftOn,
		UUID department) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO " + schema + ".membership (id, club_id, account_id, status, joined_on, left_on, "
			+ "main_department_id, created_at, updated_at, version) VALUES (?, ?, ?, ?, ?, ?, ?, now(), now(), 0)", id,
			club, account, status, joinedOn, leftOn, department);
		return id;
	}

	private String exitKind(String schema, UUID membership) {
		return jdbc.queryForObject("SELECT exit_kind FROM " + schema + ".membership WHERE id = ?", String.class,
			membership);
	}

	private Map<String, Object> stint(String schema, UUID membership) {
		return jdbc.queryForMap("SELECT * FROM " + schema + ".membership_department_stint WHERE membership_id = ?",
			membership);
	}

}
