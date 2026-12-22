package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.PositionView;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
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
