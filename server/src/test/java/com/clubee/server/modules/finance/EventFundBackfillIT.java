package com.clubee.server.modules.finance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

class EventFundBackfillIT {

	private static final PostgreSQLContainer POSTGRES =
		new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void start() {
		POSTGRES.start();
		jdbcTemplate = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
			POSTGRES.getPassword()));
	}

	@AfterAll
	static void stop() {
		POSTGRES.stop();
	}

	@Test
	void approvedEventsGetAFundAndFinishedOnesGetItSettled() {
		migrateTo("41");
		List<String> open = List.of("APPROVED", "REGISTRATION_OPEN", "ONGOING", "ENDED");
		open.forEach(status -> insertEvent(status, status, null));
		insertEvent("CLOSED", "CLOSED", null);
		open.forEach(status -> insertEvent("CANCELLED after " + status, "CANCELLED", status));
		insertEvent("DRAFT", "DRAFT", null);
		insertEvent("PENDING_APPROVAL", "PENDING_APPROVAL", null);
		insertEvent("CANCELLED after PENDING_APPROVAL", "CANCELLED", "PENDING_APPROVAL");
		insertEvent("CANCELLED after DRAFT", "CANCELLED", "DRAFT");
		insertEvent("CANCELLED long ago", "CANCELLED", null);

		migrateTo("42");

		assertThat(fundsWhere("fund.status = 'OPEN' AND fund.settled_at IS NULL"))
			.containsExactlyInAnyOrderElementsOf(open);
		assertThat(fundsWhere("fund.status = 'SETTLED' AND fund.settled_at = event.updated_at"
			+ " AND fund.settled_by IS NULL"))
			.containsExactlyInAnyOrder("CLOSED", "CANCELLED after APPROVED", "CANCELLED after REGISTRATION_OPEN",
				"CANCELLED after ONGOING", "CANCELLED after ENDED");
		assertThat(fundsWhere("fund.kind = 'EVENT' AND fund.club_id = event.club_id")).hasSize(9);
	}

	private static void migrateTo(String version) {
		Flyway.configure()
			.dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
			.target(version)
			.load()
			.migrate();
	}

	private static void insertEvent(String name, String status, String statusBeforeCancel) {
		jdbcTemplate.update("""
			INSERT INTO club_event (id, club_id, club_name, name, description, start_at, end_at, format, location,
				status, status_before_cancel, proposer_id, search_text, created_at, updated_at, version)
			VALUES (gen_random_uuid(), ?, 'CLB Guitar', ?, '', now(), now() + interval '2 hours', 'OFFLINE',
				'Hội trường', ?, ?, gen_random_uuid(), '', now() - interval '9 days', now() - interval '1 day', 0)
			""", CLUB_ID, name, status, statusBeforeCancel);
	}

	private static List<String> fundsWhere(String condition) {
		return jdbcTemplate.queryForList("SELECT event.name FROM fund JOIN club_event event ON event.id = fund.event_id"
			+ " WHERE " + condition, String.class);
	}

}
