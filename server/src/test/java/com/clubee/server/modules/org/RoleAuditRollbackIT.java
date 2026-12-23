package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.org.api.AuditLog;
import com.clubee.server.modules.term.api.TermApi;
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

@SpringBootTest
@Import(TestcontainersConfig.class)
class RoleAuditRollbackIT {

	@Autowired private MembershipProvisioning memberships;
	@Autowired private ClubAccess clubAccess;
	@Autowired private TermApi terms;
	@Autowired private Clock clock;
	@Autowired private RoleManagementService service;
	@Autowired private JdbcTemplate jdbc;
	@MockitoSpyBean private AuditLog audit;

	@Test
	void rollsBackRoleAndPermissionsWhenAuditFails() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, person);
		clubAccess.initializeRoles(club);
		clubAccess.assignFounder(club, person, today, term.endOn());
		AuditLog auditTarget = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit);
		doThrow(new IllegalStateException("audit failed")).when(auditTarget).record(any());
		assertThatThrownBy(() -> service.create(club, person,
			new CreateRoleRequest("Vai trò thử", "blue", 3, "CLUB", List.of("MEM-01"))))
			.isInstanceOf(IllegalStateException.class);
		assertThat(jdbc.queryForObject("select count(*) from org_club_role where club_id = ? and name = ?",
			Integer.class, club, "Vai trò thử")).isZero();
	}
}
