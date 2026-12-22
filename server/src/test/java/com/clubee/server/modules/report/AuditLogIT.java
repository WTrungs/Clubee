package com.clubee.server.modules.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.report.api.AuditEntry;
import com.clubee.server.modules.report.api.AuditLog;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class AuditLogIT {

	@Autowired
	private AuditLog auditLog;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@Test
	void savesSnapshotsAndRequiresTransaction() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID target = UUID.randomUUID();
		AuditEntry entry = new AuditEntry(club, actor, "ROLE_UPDATE", "ROLE", target, "Lý do", "trước", "sau");
		assertThatThrownBy(() -> auditLog.record(entry)).isInstanceOf(IllegalTransactionStateException.class);
		transaction.executeWithoutResult(status -> auditLog.record(entry));
		var row = jdbc.queryForMap("SELECT * FROM business_audit_log WHERE target_id = ?", target);
		assertThat(row).containsEntry("club_id", club).containsEntry("actor_id", actor)
			.containsEntry("action", "ROLE_UPDATE").containsEntry("target_type", "ROLE")
			.containsEntry("reason", "Lý do").containsEntry("before_value", "trước")
			.containsEntry("after_value", "sau");
		assertThat(row.get("created_at")).isNotNull();
	}

	@Test
	void auditAndBusinessChangesRollBackTogether() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
			jdbc.update("INSERT INTO system_error_observation (id) VALUES (?)", actor);
			auditLog.record(new AuditEntry(club, actor, "TEST", "TEST", actor, null, null, "after"));
			throw new IllegalStateException("rollback");
		})).isInstanceOf(IllegalStateException.class);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM business_audit_log WHERE target_id = ?", Long.class, actor))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM system_error_observation WHERE id = ?", Long.class, actor))
			.isZero();
	}

	@Test
	void failedAuditRollsBackBusinessChange() {
		UUID actor = UUID.randomUUID();
		assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
			jdbc.update("INSERT INTO system_error_observation (id) VALUES (?)", actor);
			auditLog.record(new AuditEntry(null, actor, "TEST", "TEST", actor, null, null, "after"));
		})).isInstanceOf(RuntimeException.class);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM system_error_observation WHERE id = ?", Long.class, actor))
			.isZero();
	}

}
