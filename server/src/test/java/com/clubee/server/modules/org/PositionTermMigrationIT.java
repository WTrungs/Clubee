package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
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
class PositionTermMigrationIT {
	@Autowired DataSource dataSource;
	@Autowired JdbcTemplate jdbc;

	@Test
	void backfillsOnlyUniqueContainingTermAndPreservesUnresolvedHistory() {
		String schema = "position_term_" + UUID.randomUUID().toString().replace("-", "");
		Flyway.configure().dataSource(dataSource).schemas(schema).target("23").load().migrate();
		UUID club = UUID.randomUUID();
		UUID term = UUID.randomUUID();
		UUID role = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		jdbc.update("INSERT INTO " + schema + ".term (id,club_id,name,start_on,end_on,status,created_by,created_at,updated_at,version) VALUES (?,?,'Nhiệm kỳ','2026-01-01','2026-12-31','RUNNING',?,now(),now(),0)", term, club, person);
		jdbc.update("INSERT INTO " + schema + ".org_club_role (id,club_id,template_key,name,role_level,scope_type,color,created_at,updated_at,version) VALUES (?,?,'PRESIDENT','Chủ nhiệm',1,'CLUB','navy',now(),now(),0)", role, club);
		UUID resolved = insert(schema, club, person, role, "2026-01-01");
		UUID missing = insert(schema, club, person, role, "2025-01-01");
		UUID ambiguous = insert(schema, club, person, role, "2026-06-01");
		jdbc.update("INSERT INTO " + schema + ".term (id,club_id,name,start_on,end_on,status,created_by,created_at,updated_at,version) VALUES (?,?,'Lịch sử trùng','2026-06-01','2026-12-31','CLOSED',?,now(),now(),0)", UUID.randomUUID(), club, person);
		var before = jdbc.queryForMap("SELECT * FROM " + schema + ".position_assignment WHERE id = ?", resolved);
		Flyway.configure().dataSource(dataSource).schemas(schema).target("24").load().migrate();
		assertThat(jdbc.queryForMap("SELECT * FROM " + schema + ".position_assignment WHERE id = ?", resolved))
			.containsAllEntriesOf(before).containsEntry("term_id", term).containsEntry("revoked_on", null);
		assertThat(jdbc.queryForObject("SELECT term_id FROM " + schema + ".position_assignment WHERE id = ?", UUID.class, missing)).isNull();
		assertThat(jdbc.queryForObject("SELECT term_id FROM " + schema + ".position_assignment WHERE id = ?", UUID.class, ambiguous)).isNull();
	}

	private UUID insert(String schema, UUID club, UUID person, UUID role, String start) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO " + schema + ".position_assignment (id,club_id,account_id,role,scope_type,scope_id,start_on,end_on,assigned_by,club_role_id,created_at,updated_at,version) VALUES (?,?,?,'PRESIDENT','CLUB',?,CAST(? AS date),'2026-12-31',?,?,now(),now(),0)", id, club, person, club, start, person, role);
		return id;
	}
}
