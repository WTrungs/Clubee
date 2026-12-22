package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.ClubGovernance;
import com.clubee.server.modules.account.api.ClubGovernance.TransferCommand;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.org.service.PersonnelHistoryService;
import com.clubee.server.modules.report.api.AuditLog;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

@SpringBootTest
@Import(TestcontainersConfig.class)
class ClubGovernanceIT {
	@Autowired ClubGovernance governance;
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired ClubPermissionQuery effective;
	@Autowired TermApi terms;
	@Autowired ClubRoleRepository roles;
	@Autowired ClubRolePermissionRepository permissions;
	@Autowired PositionAssignmentRepository positions;
	@Autowired PersonnelHistoryService history;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;
	@MockitoSpyBean AuditLog audit;

	@Test
	void holderQueryRequiresBothPermissionsInTheSameRole() {
		var f = fixture();
		custom(f, f.other(), "Sửa", List.of("ORG-06"));
		custom(f, f.other(), "Gán", List.of("ORG-11"));
		assertThat(effective.permissionsOf(f.club(), f.other()).roleIdsByPermission()).containsKeys("ORG-06", "ORG-11");
		assertThat(governance.findHolders(f.club()).holders()).extracting(ClubGovernance.Holder::accountId).containsExactly(f.actor());
		var joint = custom(f, f.other(), "Điều hành", List.of("ORG-06", "ORG-11"));
		assertThat(governance.findHolders(f.club()).holders()).filteredOn(holder -> holder.accountId().equals(f.other())).singleElement()
			.satisfies(holder -> assertThat(holder.roleIds()).containsExactly(joint.getClubRoleId()));
		jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), f.other());
		assertThat(governance.findHolders(f.club()).holders()).extracting(ClubGovernance.Holder::accountId).doesNotContain(f.other());
	}

	@Test
	void queryDistinguishesEmptyMissingTermAndInconsistentData() {
		var f = fixture();
		jdbc.update("update org_role_permission set enabled = false where role_id in (select id from org_club_role where club_id = ? and template_key = 'PRESIDENT') and permission_code = 'ORG-06'", f.club());
		var empty = governance.findHolders(f.club());
		assertThat(empty.status()).isEqualTo(ClubGovernance.Status.RESOLVED);
		assertThat(empty.holders()).isEmpty();
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), empty)), ErrorCode.ORG_DATA_INCONSISTENT);
		jdbc.update("update position_assignment set term_id = null where club_id = ?", f.club());
		var unknown = governance.findHolders(f.club());
		assertThat(unknown.status()).isEqualTo(ClubGovernance.Status.INCONSISTENT_DATA);
		assertThat(unknown.holders()).isEmpty();
		jdbc.update("update term set status = 'CLOSED' where id = ?", f.term().id());
		assertThat(governance.findHolders(f.club()).status()).isEqualTo(ClubGovernance.Status.NO_CURRENT_TERM);
	}

	@Test
	void activeAdministratorTransfersWithoutClubHierarchyAndKeepsOtherRoles() {
		var f = fixture();
		var extra = custom(f, f.actor(), "Cố vấn", List.of("MEM-01"));
		var before = governance.findHolders(f.club());
		var result = governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), before));
		assertThat(result.previousPositionId()).isEqualTo(before.president().positionId());
		assertThat(governance.findHolders(f.club()).president().accountId()).isEqualTo(f.other());
		assertThat(positions.findByIdAndClubId(extra.getId(), f.club()).orElseThrow().getRevokedAt()).isNull();
		assertThat(positions.findByIdAndClubId(result.previousPositionId(), f.club()).orElseThrow().getRevokedAt()).isNotNull();
		assertThat(jdbc.queryForObject("select count(*) from business_audit_log where club_id = ? and action = 'FORCE_TRANSFER_PRESIDENT' and actor_id = ? and reason = ?", Integer.class,
			f.club(), f.admin(), "Khôi phục điều hành CLB")).isEqualTo(1);
		assertThat(history.list(f.club(), f.other(), null, "GRANT_ROLE", f.other(), null, null, 0, 20).content()).hasSize(1);
	}

	@Test
	void nonAdministratorLockedAdministratorAndInvalidCandidateCannotTransfer() {
		var f = fixture();
		var state = governance.findHolders(f.club());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.actor(), f.other(), state)), ErrorCode.FORBIDDEN);
		jdbc.update("update account set status = 'LOCKED' where id = ?", f.admin());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state)), ErrorCode.FORBIDDEN);
		jdbc.update("update account set status = 'ACTIVE' where id = ?", f.admin());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), UUID.randomUUID(), state)), ErrorCode.NOT_ELIGIBLE);
		jdbc.update("update membership set status = 'PROBATION' where club_id = ? and account_id = ?", f.club(), f.other());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state)), ErrorCode.NOT_ELIGIBLE);
		assertThat(governance.findHolders(f.club()).president()).isEqualTo(state.president());
	}

	@Test
	void termModesBlockTransferAndOverdueHolderStillCounts() {
		var f = fixture();
		var state = governance.findHolders(f.club());
		jdbc.update("update term set status = 'HANDING_OVER' where id = ?", f.term().id());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state)), ErrorCode.HANDOVER_IN_PROGRESS);
		jdbc.update("update term set status = 'RUNNING', start_on = ?, end_on = ? where id = ?", f.today().minusDays(10), f.today().minusDays(1), f.term().id());
		jdbc.update("update position_assignment set start_on = ?, end_on = ? where club_id = ?", f.today().minusDays(10), f.today().minusDays(1), f.club());
		assertThat(governance.findHolders(f.club()).holders()).extracting(ClubGovernance.Holder::accountId).containsExactly(f.actor());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state)), ErrorCode.TERM_OVERDUE);
		jdbc.update("update term set status = 'CLOSED' where id = ?", f.term().id());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state)), ErrorCode.NO_RUNNING_TERM);
	}

	@Test
	void concurrentTransfersRejectStalePresidentAndKeepOnePresident() throws Exception {
		var f = fixture();
		UUID third = UUID.randomUUID();
		memberships.addFounder(f.club(), third, f.today());
		var state = governance.findHolders(f.club());
		var gate = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> attempt(f, f.other(), state, gate));
			var second = executor.submit(() -> attempt(f, third, state, gate));
			gate.countDown();
			assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS))).containsExactlyInAnyOrder("TRANSFERRED", "VERSION_CONFLICT");
		}
		assertThat(jdbc.queryForObject("select count(*) from position_assignment where club_id = ? and role = 'PRESIDENT' and revoked_at is null", Integer.class, f.club())).isEqualTo(1);
		assertThat(positions.findByClubId(f.club())).hasSize(2);
	}

	@Test
	void auditFailureRollsBackBothPositionsAndAllTransferRecords() {
		var f = fixture();
		var state = governance.findHolders(f.club());
		AuditLog target = AopTestUtils.getUltimateTargetObject(audit);
		doThrow(new IllegalStateException("Audit unavailable")).when(target).record(any());
		assertThatThrownBy(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state))).isInstanceOf(IllegalStateException.class);
		assertThat(governance.findHolders(f.club()).president()).isEqualTo(state.president());
		assertThat(positions.findByClubId(f.club())).hasSize(1);
		assertThat(jdbc.queryForObject("select count(*) from business_audit_log where club_id = ? and action = 'FORCE_TRANSFER_PRESIDENT'", Integer.class, f.club())).isZero();
	}

	@Test
	void missingPresidentTemplateIsRestoredWithoutChangingArchivedRole() {
		var f = fixture();
		custom(f, f.actor(), "Điều hành dự phòng", List.of("ORG-06", "ORG-11"));
		var old = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.PRESIDENT).orElseThrow();
		old.archive(java.time.Instant.now(clock));
		roles.saveAndFlush(old);
		var archivedState = governance.findHolders(f.club());
		assertError(() -> governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), archivedState)), ErrorCode.ORG_DATA_INCONSISTENT);
		assertThat(roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.PRESIDENT)).isEmpty();
		var previous = positions.findByIdAndClubId(archivedState.president().positionId(), f.club()).orElseThrow();
		previous.forceRevoke(f.today().minusDays(1), java.time.Instant.now(clock), "Kết thúc chức vụ trước khi lưu trữ");
		positions.saveAndFlush(previous);
		var state = governance.findHolders(f.club());
		assertThat(state.president()).isNull();
		governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state));
		var restored = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.PRESIDENT).orElseThrow();
		assertThat(restored.getId()).isNotEqualTo(old.getId());
		assertThat(jdbc.queryForObject("select archived_at is not null from org_club_role where id = ?", Boolean.class, old.getId())).isTrue();
		assertThat(governance.findHolders(f.club()).president().accountId()).isEqualTo(f.other());
	}

	@Test
	void transferCanShortenScheduledRevocationAndRejectsWrongTermAndShortReason() {
		var f = fixture();
		var original = governance.findHolders(f.club());
		assertError(() -> governance.forceTransfer(f.club(), new TransferCommand(f.admin(), f.other(), UUID.randomUUID(), original.president(), "Lý do hợp lệ")), ErrorCode.VERSION_CONFLICT);
		assertError(() -> governance.forceTransfer(f.club(), new TransferCommand(f.admin(), f.other(), f.term().id(), original.president(), "x")), ErrorCode.VALIDATION);
		jdbc.update("update position_assignment set revoked_at = current_timestamp, revoked_on = ?, revoke_reason = 'Thu hồi hẹn ngày' where id = ?", f.today().plusDays(5), original.president().positionId());
		var state = governance.findHolders(f.club());
		governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state));
		assertThat(positions.findByIdAndClubId(state.president().positionId(), f.club()).orElseThrow().getRevokedOn()).isEqualTo(f.today().minusDays(1));
	}

	@Test
	void currentLegacyPositionGetsRecordedSnapshotWhenTransferEndsIt() {
		var f = fixture();
		var state = governance.findHolders(f.club());
		jdbc.update("update position_assignment set assignment_snapshot = null where id = ?", state.president().positionId());
		governance.forceTransfer(f.club(), command(f, f.admin(), f.other(), state));
		assertThat(positions.findByIdAndClubId(state.president().positionId(), f.club()).orElseThrow().getAssignmentSnapshot()).isNotBlank();
	}

	private String attempt(Fixture f, UUID candidate, ClubGovernance.State state, CountDownLatch gate) throws Exception {
		gate.await();
		try { governance.forceTransfer(f.club(), command(f, f.admin(), candidate, state)); return "TRANSFERRED"; }
		catch (BusinessException error) { return error.getErrorCode().name(); }
	}

	private TransferCommand command(Fixture f, UUID admin, UUID candidate, ClubGovernance.State state) {
		return new TransferCommand(admin, candidate, f.term().id(), state.president(), "Khôi phục điều hành CLB");
	}

	private PositionAssignment custom(Fixture f, UUID holder, String name, List<String> codes) {
		var role = roles.saveAndFlush(ClubRole.custom(f.club(), name, 3, ScopeType.CLUB, "blue", f.actor()));
		codes.forEach(code -> permissions.save(ClubRolePermission.of(role.getId(), code)));
		return positions.saveAndFlush(PositionAssignment.customStanding(f.club(), holder, role, ScopeType.CLUB, f.club(), f.today(), f.term().endOn(), f.actor(), f.term().id()));
	}

	private void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode expected) {
		assertThatThrownBy(action).isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(expected);
	}

	private Fixture fixture() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID other = UUID.randomUUID();
		UUID admin = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		jdbc.update("insert into account (id, email, full_name, password_hash, status, account_type, created_at, updated_at, version) values (?, ?, ?, ?, 'ACTIVE', 'ADMIN', current_timestamp, current_timestamp, 0)",
			admin, admin + "@example.test", "Quản trị thử nghiệm", "unusedTestHash");
		memberships.addFounder(club, actor, today);
		memberships.addFounder(club, other, today);
		var term = terms.startFirstTerm(club, today, actor);
		access.initializeRoles(club);
		access.assignFounder(club, actor, today, term.endOn());
		return new Fixture(club, actor, other, admin, term, today);
	}

	private record Fixture(UUID club, UUID actor, UUID other, UUID admin, TermView term, LocalDate today) {
	}
}
