package com.clubee.server.modules.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.api.ClubGovernance;
import com.clubee.server.modules.account.api.PresidencyNotice;
import com.clubee.server.modules.account.dto.PresidencyTransferView;
import com.clubee.server.modules.account.service.AccountService;
import com.clubee.server.modules.account.service.PresidencyTransferService;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
@Import({TestcontainersConfig.class, PresidencyTransferFlowIT.TimeConfig.class})
class PresidencyTransferFlowIT {
	@TestConfiguration
	static class TimeConfig {
		@Bean @Primary Clock transferClock() { return Clock.fixed(Instant.now().truncatedTo(ChronoUnit.SECONDS), ZoneId.of("Asia/Ho_Chi_Minh")); }
	}
	@Autowired PresidencyTransferService service;
	@Autowired AccountService accountService;
	@Autowired ClubGovernance governance;
	@Autowired ClubRepository clubs;
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;
	@Autowired PasswordEncoder encoder;
	@MockitoSpyBean PresidencyNotice notices;

	@Test
	void completesWithHistoryAuditAndInAppNotificationsOnly() {
		var f = fixture();
		UUID probation = account(false);
		UUID onLeave = account(false);
		memberships.createIfMissing(membershipSeed(f.club(), probation, MemberStatus.PROBATION));
		memberships.createIfMissing(membershipSeed(f.club(), onLeave, MemberStatus.ON_LEAVE));
		var request = create(f);
		assertThat(service.list(f.admin())).extracting(PresidencyTransferView::id).contains(request.id());
		assertThat(service.candidates(f.admin(), request.id())).extracting(PresidencyTransferService.Candidate::accountId).containsExactlyInAnyOrder(f.founder(), f.requester().id());
		var result = service.complete(f.admin(), request.id(), f.requester().id());
		assertThat(result.status()).isEqualTo("COMPLETED");
		assertThat(result.resolvedBy()).isEqualTo(f.admin().id());
		assertThat(result.successorId()).isEqualTo(f.requester().id());
		assertThat(governance.findHolders(f.club()).president().accountId()).isEqualTo(f.requester().id());
		assertThat(count("select count(*) from audit_log where club_id = ? and action = 'FORCE_TRANSFER_PRESIDENT' and reason = 'Khôi phục điều hành CLB'", f.club())).isEqualTo(1);
		assertThat(count("select count(*) from position_assignment where club_id = ? and revoked_at is not null", f.club())).isEqualTo(1);
		assertThat(jdbc.queryForList("select r.account_id from notification_recipient r join notification n on n.id = r.notification_id where n.club_id = ? and n.title = 'Thay đổi chủ nhiệm CLB'", UUID.class, f.club())).containsExactlyInAnyOrder(f.founder(), f.requester().id(), probation, onLeave);
		assertThat(count("select count(*) from notification_recipient r join notification n on n.id = r.notification_id where n.club_id = ? and (r.email or r.push)", f.club())).isZero();
		assertError(() -> service.complete(f.admin(), request.id(), f.founder()), ErrorCode.VERSION_CONFLICT);
		assertError(() -> service.candidates(f.admin(), request.id()), ErrorCode.NOT_FOUND);
	}

	@Test
	void enforcesAdministratorAndRequestScopedCandidates() {
		var f = fixture();
		var request = create(f);
		assertError(() -> service.list(f.requester()), ErrorCode.ADMIN_ONLY);
		assertError(() -> service.candidates(f.requester(), request.id()), ErrorCode.ADMIN_ONLY);
		assertError(() -> service.complete(f.requester(), request.id(), f.requester().id()), ErrorCode.ADMIN_ONLY);
		UUID outsider = account(false);
		memberships.addFounder(UUID.randomUUID(), outsider, LocalDate.now(clock));
		assertError(() -> service.complete(f.admin(), request.id(), outsider), ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
		assertError(() -> service.create(new CurrentUser(outsider, "USER"), f.club(), "Lý do hợp lệ"), ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
		jdbc.update("update account set status = 'LOCKED' where id = ?", f.admin().id());
		assertError(() -> service.candidates(f.admin(), request.id()), ErrorCode.ADMIN_ONLY);
	}

	@Test
	void rechecksRequesterAndCandidateMembership() {
		var f = fixture();
		var request = create(f);
		jdbc.update("update membership set status = 'PROBATION' where club_id = ? and account_id = ?", f.club(), f.requester().id());
		assertError(() -> service.complete(f.admin(), request.id(), f.requester().id()), ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
		assertThat(governance.findHolders(f.club()).president().accountId()).isEqualTo(f.founder());
		assertError(() -> service.complete(f.admin(), request.id(), f.founder()), ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
		assertThat(count("select count(*) from presidency_transfer_request where id = ? and status = 'PENDING'", request.id())).isEqualTo(1);
	}

	@Test
	void handlesExactThirtyDaysAndNeverLoggedInAccounts() {
		var f = fixture();
		jdbc.update("update account set last_login_at = ? where id = ?", java.sql.Timestamp.from(clock.instant().minus(30, ChronoUnit.DAYS)), f.founder());
		assertError(() -> create(f), ErrorCode.PRESIDENCY_TRANSFER_TOO_EARLY);
		jdbc.update("update account set last_login_at = null, created_at = ? where id = ?", java.sql.Timestamp.from(clock.instant().minus(30, ChronoUnit.DAYS)), f.founder());
		assertError(() -> create(f), ErrorCode.PRESIDENCY_TRANSFER_TOO_EARLY);
		jdbc.update("update account set created_at = ? where id = ?", java.sql.Timestamp.from(clock.instant().minus(30, ChronoUnit.DAYS).minusSeconds(1)), f.founder());
		assertThat(create(f).status()).isEqualTo("PENDING");
	}

	@Test
	void loginAfterSubmissionPreventsCompletion() {
		var f = fixture();
		var request = create(f);
		accountService.authenticate(f.founder() + "@example.test", "TransferTest123");
		assertError(() -> service.complete(f.admin(), request.id(), f.requester().id()), ErrorCode.PRESIDENCY_TRANSFER_TOO_EARLY);
		assertThat(count("select count(*) from notification where club_id = ?", f.club())).isZero();
	}

	@Test
	void rejectsEmptyAndUnresolvedHolderGroups() {
		var f = fixture();
		var request = create(f);
		jdbc.update("update org_role_permission set enabled = false where role_id in (select id from org_club_role where club_id = ?) and permission_code = 'ORG-06'", f.club());
		assertError(() -> create(f), ErrorCode.ORG_DATA_INCONSISTENT);
		assertError(() -> service.complete(f.admin(), request.id(), f.requester().id()), ErrorCode.ORG_DATA_INCONSISTENT);
		jdbc.update("update term set status = 'CLOSED' where club_id = ?", f.club());
		assertError(() -> create(f), ErrorCode.ORG_DATA_INCONSISTENT);
	}

	@Test
	void notificationFailureRollsBackTransferRequestAuditAndHistory() {
		var f = fixture();
		var request = create(f);
		doAnswer(invocation -> { invocation.callRealMethod(); throw new IllegalStateException("Notice unavailable"); }).when(notices).transferred(any(), any(), any());
		assertThatThrownBy(() -> service.complete(f.admin(), request.id(), f.requester().id())).isInstanceOf(IllegalStateException.class);
		assertThat(governance.findHolders(f.club()).president().accountId()).isEqualTo(f.founder());
		assertThat(count("select count(*) from presidency_transfer_request where id = ? and status = 'PENDING'", request.id())).isEqualTo(1);
		assertThat(count("select count(*) from position_assignment where club_id = ?", f.club())).isEqualTo(1);
		assertThat(count("select count(*) from audit_log where club_id = ? and action = 'FORCE_TRANSFER_PRESIDENT'", f.club())).isZero();
		assertThat(count("select count(*) from notification where club_id = ?", f.club())).isZero();
	}

	@Test
	void concurrentAdministratorsCanCompleteOnlyOnce() throws Exception {
		var f = fixture();
		var request = create(f);
		var gate = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> attempt(f, request.id(), gate));
			var second = executor.submit(() -> attempt(f, request.id(), gate));
			gate.countDown();
			assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS))).containsExactlyInAnyOrder("COMPLETED", "VERSION_CONFLICT");
		}
		assertThat(count("select count(*) from notification where club_id = ?", f.club())).isEqualTo(1);
	}

	@Test
	void loginWaitsForTransferTransactionToReleaseHolderLock() throws Exception {
		var f = fixture();
		var request = create(f);
		var entered = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		doAnswer(invocation -> {
			entered.countDown();
			if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Transfer wait timed out");
			return invocation.callRealMethod();
		}).when(notices).transferred(any(), any(), any());
		try (var executor = Executors.newFixedThreadPool(2)) {
			var transfer = executor.submit(() -> service.complete(f.admin(), request.id(), f.requester().id()));
			try {
				assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
				var login = executor.submit(() -> accountService.authenticate(f.founder() + "@example.test", "TransferTest123"));
				assertThatThrownBy(() -> login.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(java.util.concurrent.TimeoutException.class);
				release.countDown();
				assertThat(transfer.get(10, TimeUnit.SECONDS).status()).isEqualTo("COMPLETED");
				assertThat(login.get(10, TimeUnit.SECONDS).getLastLoginAt()).isNotNull();
			}
			finally { release.countDown(); }
		}
	}

	@Test
	void dissolvedClubAndExistingPresidentCannotBeSelected() {
		var f = fixture();
		var request = create(f);
		assertError(() -> service.complete(f.admin(), request.id(), f.founder()), ErrorCode.INVALID_TRANSITION);
		jdbc.update("update club set status = 'DISSOLVED' where id = ?", f.club());
		assertError(() -> create(f), ErrorCode.CLUB_DISSOLVED);
		assertError(() -> service.complete(f.admin(), request.id(), f.requester().id()), ErrorCode.CLUB_DISSOLVED);
	}

	private String attempt(Fixture f, UUID id, CountDownLatch gate) throws Exception {
		gate.await();
		try { return service.complete(f.admin(), id, f.requester().id()).status(); }
		catch (BusinessException error) { return error.getErrorCode().name(); }
	}
	private PresidencyTransferView create(Fixture f) { return service.create(f.requester(), f.club(), "Khôi phục điều hành CLB"); }
	private int count(String sql, UUID id) { return jdbc.queryForObject(sql, Integer.class, id); }
	private static void assertError(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}
	private MembershipSeed membershipSeed(UUID clubId, UUID accountId, MemberStatus status) {
		return new MembershipSeed(clubId, accountId, status, LocalDate.now(clock), null, null, clock.instant(), null, null,
			null, null, null, null, null);
	}
	private UUID account(boolean admin) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into account (id, email, full_name, password_hash, status, account_type, created_at, updated_at, version) values (?, ?, ?, ?, 'ACTIVE', ?, ?, current_timestamp, 0)",
			id, id + "@example.test", "Tài khoản thử nghiệm", encoder.encode("TransferTest123"), admin ? "ADMIN" : "USER", java.sql.Timestamp.from(clock.instant().minus(45, ChronoUnit.DAYS)));
		return id;
	}
	private Fixture fixture() {
		UUID founder = account(false);
		UUID requester = account(false);
		UUID admin = account(true);
		LocalDate today = LocalDate.now(clock);
		UUID club = clubs.saveAndFlush(Club.found("CLB thử nghiệm " + UUID.randomUUID(), "TEST", "Học thuật", "CLB thử nghiệm", today)).getId();
		memberships.addFounder(club, founder, today);
		memberships.addFounder(club, requester, today);
		var term = terms.startFirstTerm(club, today, founder);
		access.initializeRoles(club);
		access.assignFounder(club, founder, today, term.endOn());
		return new Fixture(club, founder, new CurrentUser(requester, "USER"), new CurrentUser(admin, "ADMIN"));
	}
	private record Fixture(UUID club, UUID founder, CurrentUser requester, CurrentUser admin) { }
}
