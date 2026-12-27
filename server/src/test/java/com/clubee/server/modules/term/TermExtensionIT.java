package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.dto.CreatePositionRequest;
import com.clubee.server.modules.org.dto.RevokePositionRequest;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.org.service.PositionService;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.ExtendTermRequest;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import com.clubee.server.modules.term.repository.TermExtensionRepository;
import com.clubee.server.modules.term.service.TermExtensionService;
import com.clubee.server.modules.term.service.TermQueryService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class TermExtensionIT {
	@Autowired private TermExtensionService service;
	@Autowired private TermQueryService query;
	@Autowired private TermRepository terms;
	@Autowired private TermExtensionRepository histories;
	@Autowired private AccountRepository accounts;
	@Autowired private MembershipRepository memberships;
	@Autowired private ClubAccess access;
	@Autowired private ClubRoleRepository roles;
	@Autowired private ClubRolePermissionRepository permissions;
	@Autowired private PositionAssignmentRepository positions;
	@Autowired private PositionService positionService;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private PlatformTransactionManager transactionManager;

	@Test
	void persistsExtensionsMovesOnlyMatchingPositionsAndKeepsActorSnapshot() {
		var f = fixture();
		var role = custom(f, "Điều phối", f.actor());
		var moved = assignment(f, role, member(f), f.term().getEndOn());
		var shorter = assignment(f, role, member(f), today().plusDays(10));
		var revoked = assignment(f, role, member(f), f.term().getEndOn());
		revoked.revoke(today().minusDays(1), Instant.now(), "Đã thu hồi");
		positions.saveAndFlush(revoked);
		var closed = terms.saveAndFlush(Term.of(f.club(), "Kỳ đã đóng", today().minusYears(2), today().minusYears(1), TermStatus.CLOSED, f.actor()));
		var oldPosition = PositionAssignment.customStanding(f.club(), member(f), role, ScopeType.CLUB, f.club(),
			closed.getStartOn(), closed.getEndOn(), f.actor(), closed.getId());
		positions.saveAndFlush(oldPosition);
		String snapshot = positions.findByIdAndClubId(f.founder().getId(), f.club()).orElseThrow().getAssignmentSnapshot();
		assertThat(service.detail(f.club(), f.term().getId(), f.actor()).positionsEndingWithTerm()).isEqualTo(2);
		var saved = extend(f);
		assertThat(saved.version()).isEqualTo(f.term().getVersion() + 1);
		assertThat(saved.extensions()).singleElement().satisfies(entry -> {
			assertThat(entry.movedPositions()).isEqualTo(2);
			assertThat(entry.reason()).isEqualTo("Lùi lịch đại hội");
			assertThat(entry.extendedBy().fullName()).isEqualTo("Người gia hạn");
		});
		assertThat(position(f, moved.getId()).getEndOn()).isEqualTo(saved.endOn());
		assertThat(position(f, moved.getId()).getVersion()).isEqualTo(moved.getVersion() + 1);
		assertThat(position(f, shorter.getId()).getEndOn()).isEqualTo(shorter.getEndOn());
		assertThat(position(f, revoked.getId()).getEndOn()).isEqualTo(revoked.getEndOn());
		assertThat(position(f, oldPosition.getId()).getEndOn()).isEqualTo(closed.getEndOn());
		assertThat(position(f, f.founder().getId()).getAssignmentSnapshot()).isEqualTo(snapshot);
		assertThat(histories.findByTermIdOrderByToEndOnAsc(f.term().getId()).getFirst().getPositionIds())
			.containsExactlyInAnyOrder(f.founder().getId(), moved.getId());
		var actor = accounts.findById(f.actor()).orElseThrow();
		actor.updateProfile("Tên đã đổi", null, null);
		accounts.saveAndFlush(actor);
		assertThat(service.detail(f.club(), f.term().getId(), f.actor()).extensions().getFirst().extendedBy().fullName())
			.isEqualTo("Người gia hạn");
		var again = service.extend(f.club(), f.term().getId(), f.actor(),
			new ExtendTermRequest(saved.endOn().plusDays(365).toString(), "Lần gia hạn tiếp theo", saved.version()));
		assertThat(again.extensions()).hasSize(2);
		assertThat(again.extensions().get(1).fromEndOn()).isEqualTo(saved.endOn());
		assertThat(auditCount(f)).isEqualTo(2);
		assertThat(service.detail(f.club(), f.term().getId(), f.actor())).isEqualTo(again);
		assertThat(noticeCount(f)).isEqualTo(2);
	}

	@Test
	void rollbackAfterAllWritesRestoresPositionsTermHistoryAndAuditAndSendsNoNotice() {
		var f = fixture();
		var role = custom(f, "Điều phối", f.actor());
		var moved = assignment(f, role, member(f), f.term().getEndOn());
		var tx = new TransactionTemplate(transactionManager);
		assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
			extend(f);
			assertThat(auditCount(f)).isEqualTo(1);
			assertThat(histories.findByTermIdOrderByToEndOnAsc(f.term().getId())).hasSize(1);
			assertThat(noticeCount(f)).isZero();
			throw new IllegalStateException("Simulated failure after writes");
		})).isInstanceOf(IllegalStateException.class).hasMessage("Simulated failure after writes");
		assertThat(terms.findByIdAndClubId(f.term().getId(), f.club()).orElseThrow().getEndOn()).isEqualTo(f.term().getEndOn());
		assertThat(position(f, moved.getId()).getEndOn()).isEqualTo(moved.getEndOn());
		assertThat(position(f, moved.getId()).getVersion()).isEqualTo(moved.getVersion());
		assertThat(histories.findByTermIdOrderByToEndOnAsc(f.term().getId())).isEmpty();
		assertThat(auditCount(f)).isZero();
		assertThat(noticeCount(f)).isZero();
	}

	@Test
	void enforcesSmallPermissionsClubScopeAndStateWithoutGrantingTerm01ExtensionRights() {
		var f = fixture();
		UUID manager = member(f);
		var role = custom(f, "Quản lý nhiệm kỳ", f.actor());
		permissions.save(ClubRolePermission.of(role.getId(), "TERM-01"));
		assignment(f, role, manager, f.term().getEndOn());
		assertCode(() -> service.extend(f.club(), f.term().getId(), manager, request(f)), ErrorCode.FORBIDDEN);
		assertThat(service.detail(f.club(), f.term().getId(), manager).positionsEndingWithTerm()).isNull();
		permissions.save(ClubRolePermission.of(role.getId(), "TERM-02"));
		assertThat(query.list(f.club(), manager).getFirst().allowedActions()).contains("EXTEND", "VIEW_DETAILS");
		assertCode(() -> service.extend(f.club(), f.term().getId(), UUID.randomUUID(), request(f)), ErrorCode.NOT_A_MEMBER);
		var other = fixture();
		assertCode(() -> service.extend(other.club(), f.term().getId(), other.actor(), request(f)), ErrorCode.TERM_NOT_FOUND);
		var preparing = terms.saveAndFlush(Term.of(f.club(), "Kỳ chuẩn bị", today(), today().plusYears(1), TermStatus.PREPARING, f.actor()));
		assertCode(() -> service.extend(f.club(), preparing.getId(), manager,
			new ExtendTermRequest(today().plusYears(2).toString(), "Lý do hợp lệ", 0L)), ErrorCode.TERM_NOT_RUNNING);
		assertThat(service.extend(f.club(), f.term().getId(), manager, request(f)).extensions()).hasSize(1);
	}

	@Test
	void overdueExtensionRestoresStandingAssignmentAndCanMoveZeroPositions() {
		var f = fixture();
		LocalDate oldEnd = today().minusDays(1);
		jdbc.update("update term set end_on = ? where id = ?", oldEnd, f.term().getId());
		jdbc.update("update position_assignment set end_on = ? where club_id = ?", oldEnd, f.club());
		var role = custom(f, "Điều phối", f.actor());
		UUID candidate = member(f);
		var assignment = new CreatePositionRequest(candidate, "CUSTOM", role.getId(), f.club(), today(), today().plusDays(10));
		assertCode(() -> positionService.assign(f.club(), f.actor(), assignment), ErrorCode.TERM_OVERDUE);
		var saved = service.extend(f.club(), f.term().getId(), f.actor(),
			new ExtendTermRequest(today().plusDays(60).toString(), "Gia hạn kỳ quá hạn", f.term().getVersion()));
		assertThat(saved.extensions().getFirst().movedPositions()).isEqualTo(1);
		positionService.assign(f.club(), f.actor(), assignment);
		jdbc.update("update position_assignment set end_on = ? where club_id = ?", today().plusDays(10), f.club());
		var zero = service.extend(f.club(), f.term().getId(), f.actor(),
			new ExtendTermRequest(saved.endOn().plusDays(1).toString(), "Không còn chức cùng hạn", saved.version()));
		assertThat(zero.extensions().getLast().movedPositions()).isZero();
	}

	@Test
	void simultaneousExtensionsWithSameVersionCommitOnlyOneHistory() throws Exception {
		var f = fixture();
		assertThat(race(() -> extend(f), () -> extend(f))).containsExactlyInAnyOrder("OK", "VERSION_CONFLICT");
		assertThat(histories.findByTermIdOrderByToEndOnAsc(f.term().getId())).hasSize(1);
		assertThat(auditCount(f)).isEqualTo(1);
	}

	@Test
	void serializesExtensionWithPositionAssignmentAndRevocation() throws Exception {
		var f = fixture();
		var role = custom(f, "Điều phối", f.actor());
		UUID candidate = member(f);
		assertThat(race(() -> extend(f), () -> positionService.assign(f.club(), f.actor(),
			new CreatePositionRequest(candidate, "CUSTOM", role.getId(), f.club(), today(), f.term().getEndOn()))))
			.containsOnly("OK");
		var assigned = positions.findByClubIdAndAccountId(f.club(), candidate).getFirst();
		var history = histories.findByTermIdOrderByToEndOnAsc(f.term().getId()).getFirst();
		assertThat(assigned.getEndOn()).isEqualTo(history.getPositionIds().contains(assigned.getId()) ? history.getToEndOn() : history.getFromEndOn());
		var g = fixture();
		var target = assignment(g, custom(g, "Điều phối", g.actor()), member(g), g.term().getEndOn());
		var outcomes = race(() -> extend(g), () -> positionService.revoke(g.club(), g.actor(), target.getId(),
			new RevokePositionRequest("Kết thúc chức vụ", today(), target.getVersion())));
		assertThat(outcomes.getFirst()).isEqualTo("OK");
		assertThat(outcomes.getLast()).isIn("OK", "VERSION_CONFLICT");
		var changed = position(g, target.getId());
		var recorded = histories.findByTermIdOrderByToEndOnAsc(g.term().getId()).getFirst();
		assertThat(recorded.getPositionIds().contains(target.getId())).isEqualTo(changed.getRevokedAt() == null);
	}

	@Test
	void invalidStoredPositionStopsExtensionWithoutPartialChanges() {
		var f = fixture();
		UUID user = account("Người tạm nghỉ");
		memberships.saveAndFlush(Membership.of(f.club(), user, MemberStatus.ON_LEAVE, f.term().getStartOn(), null, null));
		var invalid = assignment(f, custom(f, "Điều phối", f.actor()), user, f.term().getEndOn());
		jdbc.update("update position_assignment set start_on = ? where id = ?", f.term().getStartOn().minusDays(1), invalid.getId());
		assertCode(() -> extend(f), ErrorCode.ORG_DATA_INCONSISTENT);
		assertThat(position(f, f.founder().getId()).getEndOn()).isEqualTo(f.term().getEndOn());
		assertThat(histories.findByTermIdOrderByToEndOnAsc(f.term().getId())).isEmpty();
		assertThat(auditCount(f)).isZero();
	}

	@Test
	void auditWriteFailureRollsBackAlreadyUpdatedTermPositionsAndHistory() {
		var f = fixture();
		var target = assignment(f, custom(f, "Điều phối", f.actor()), member(f), f.term().getEndOn());
		String constraint = "term_extension_audit_" + f.club().toString().replace("-", "");
		jdbc.execute("alter table audit_log add constraint " + constraint
			+ " check (action <> 'TERM_EXTEND' or club_id <> '" + f.club() + "'::uuid)");
		try {
			assertThatThrownBy(() -> extend(f)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
			assertThat(terms.findByIdAndClubId(f.term().getId(), f.club()).orElseThrow().getEndOn()).isEqualTo(f.term().getEndOn());
			assertThat(position(f, target.getId()).getEndOn()).isEqualTo(target.getEndOn());
			assertThat(position(f, target.getId()).getVersion()).isEqualTo(target.getVersion());
			assertThat(histories.findByTermIdOrderByToEndOnAsc(f.term().getId())).isEmpty();
			assertThat(auditCount(f)).isZero();
			assertThat(noticeCount(f)).isZero();
		} finally {
			jdbc.execute("alter table audit_log drop constraint " + constraint);
		}
	}

	private Fixture fixture() {
		UUID club = UUID.randomUUID();
		UUID actor = account("Người gia hạn");
		memberships.saveAndFlush(Membership.founder(club, actor, today().minusDays(30)));
		var term = terms.saveAndFlush(Term.of(club, "Nhiệm kỳ kiểm thử", today().minusDays(30), today().plusDays(60), TermStatus.RUNNING, actor));
		access.initializeRoles(club);
		access.assignFounder(club, actor, term.getStartOn(), term.getEndOn());
		return new Fixture(club, actor, term, positions.findByClubIdAndAccountId(club, actor).getFirst());
	}

	private UUID account(String name) {
		var account = Account.register(UUID.randomUUID() + "@term.test", name, "unused-test-password-hash");
		account.activate();
		return accounts.saveAndFlush(account).getId();
	}

	private UUID member(Fixture f) {
		UUID id = account("Người giữ chức");
		memberships.saveAndFlush(Membership.of(f.club(), id, MemberStatus.ACTIVE, f.term().getStartOn(), null, null));
		return id;
	}

	private ClubRole custom(Fixture f, String name, UUID actor) {
		return roles.saveAndFlush(ClubRole.custom(f.club(), name, 2, ScopeType.CLUB, "blue", actor));
	}

	private PositionAssignment assignment(Fixture f, ClubRole role, UUID user, LocalDate end) {
		return positions.saveAndFlush(PositionAssignment.customStanding(f.club(), user, role, ScopeType.CLUB,
			f.club(), f.term().getStartOn(), end, f.actor(), f.term().getId()));
	}

	private PositionAssignment position(Fixture f, UUID id) {
		return positions.findByIdAndClubId(id, f.club()).orElseThrow();
	}

	private com.clubee.server.modules.term.dto.TermDetailResponse extend(Fixture f) {
		return service.extend(f.club(), f.term().getId(), f.actor(), request(f));
	}

	private static ExtendTermRequest request(Fixture f) {
		return new ExtendTermRequest(f.term().getEndOn().plusDays(30).toString(), "  Lùi lịch đại hội  ", f.term().getVersion());
	}

	private long auditCount(Fixture f) {
		return jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'TERM_EXTEND'", Long.class, f.club());
	}

	private long noticeCount(Fixture f) {
		return jdbc.queryForObject("select count(*) from notification where club_id = ? and category = 'TERM'", Long.class, f.club());
	}

	private static LocalDate today() {
		return LocalDate.now(ClockConfig.ZONE);
	}

	private static List<String> race(Runnable first, Runnable second) throws Exception {
		var ready = new CountDownLatch(2);
		var start = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var futures = List.of(first, second).stream().map(action -> executor.submit((Callable<String>) () -> {
				ready.countDown();
				if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Race start timed out");
				try { action.run(); return "OK"; }
				catch (BusinessException error) { return error.getErrorCode().name(); }
			})).toList();
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			return List.of(futures.getFirst().get(30, TimeUnit.SECONDS), futures.getLast().get(30, TimeUnit.SECONDS));
		}
	}

	private static void assertCode(Runnable action, ErrorCode code) {
		assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

	private record Fixture(UUID club, UUID actor, Term term, PositionAssignment founder) {
	}
}
