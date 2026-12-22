package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class RoleConcurrencyIT {

	@Autowired private MembershipProvisioning memberships;
	@Autowired private ClubAccess access;
	@Autowired private TermApi terms;
	@Autowired private ClubRoleRepository roles;
	@Autowired private RoleManagementService service;
	@Autowired private ClubMutationLock lock;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private PlatformTransactionManager manager;
	@Autowired private Clock clock;

	@Test
	void sameNameIsCheckedAfterPriorTransactionCommits() throws Exception {
		var fixture = fixture();
		CountDownLatch written = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch started = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(2)) {
			Future<?> first = pool.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
				service.create(fixture.club(), fixture.person(), request("Cố vấn"));
				written.countDown();
				await(release);
			}));
			try {
				assertThat(written.await(10, TimeUnit.SECONDS)).isTrue();
				Future<?> second = pool.submit(() -> {
					started.countDown();
					service.create(fixture.club(), fixture.person(), request("Cố vấn"));
				});
				assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
				assertThatThrownBy(() -> second.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				release.countDown();
				first.get(10, TimeUnit.SECONDS);
				assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS))
					.isInstanceOf(ExecutionException.class).hasCauseInstanceOf(BusinessException.class)
					.satisfies(error -> assertThat(((BusinessException) error.getCause()).getErrorCode()).isEqualTo(ErrorCode.VALIDATION));
				assertThat(jdbc.queryForObject("select count(*) from org_club_role where club_id = ? and name = ?",
					Integer.class, fixture.club(), "Cố vấn")).isEqualTo(1);
				assertThat(jdbc.queryForObject("select count(*) from business_audit_log where club_id = ? and action = ?",
					Integer.class, fixture.club(), "CREATE_ROLE")).isEqualTo(1);
			}
			finally {
				release.countDown();
			}
		}
	}

	@Test
	void differentNamesInSameClubWaitAndBothSucceed() throws Exception {
		var fixture = fixture();
		CountDownLatch written = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch started = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(2)) {
			Future<?> first = pool.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
				service.create(fixture.club(), fixture.person(), request("Cố vấn"));
				written.countDown();
				await(release);
			}));
			try {
				assertThat(written.await(10, TimeUnit.SECONDS)).isTrue();
				Future<?> second = pool.submit(() -> {
					started.countDown();
					service.create(fixture.club(), fixture.person(), request("Điều phối"));
				});
				assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
				assertThatThrownBy(() -> second.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				release.countDown();
				first.get(10, TimeUnit.SECONDS);
				second.get(10, TimeUnit.SECONDS);
				assertThat(jdbc.queryForObject("select count(*) from org_club_role where club_id = ? and name in (?, ?)",
					Integer.class, fixture.club(), "Cố vấn", "Điều phối")).isEqualTo(2);
			}
			finally {
				release.countDown();
			}
		}
	}

	@Test
	void waitsForPermissionChangeThenRechecksAuthority() throws Exception {
		var fixture = fixture();
		UUID role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(fixture.club(), PositionRole.PRESIDENT).orElseThrow().getId();
		assertBlockedAfterChange(fixture, () -> jdbc.update(
			"update org_role_permission set permission_code = 'FIN-02' where role_id = ? and permission_code = 'ORG-05'", role),
			ErrorCode.FORBIDDEN);
		var positionFixture = fixture();
		assertBlockedAfterChange(positionFixture, () -> jdbc.update(
			"update position_assignment set revoked_at = now() where club_id = ? and account_id = ?",
			positionFixture.club(), positionFixture.person()), ErrorCode.FORBIDDEN);
	}

	@Test
	void waitsForMembershipAndTermChangesThenRechecks() throws Exception {
		var memberFixture = fixture();
		assertBlockedAfterChange(memberFixture, () -> jdbc.update(
			"update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", memberFixture.club(), memberFixture.person()),
			ErrorCode.NOT_A_MEMBER);
		var termFixture = fixture();
		assertBlockedAfterChange(termFixture, () -> jdbc.update(
			"update term set status = 'CLOSED' where club_id = ?", termFixture.club()), ErrorCode.FORBIDDEN);
	}

	@Test
	void differentClubIsNotBlockedAndRollbackReleasesLock() throws Exception {
		var first = fixture();
		var second = fixture();
		CountDownLatch held = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		try (var pool = Executors.newSingleThreadExecutor()) {
			Future<?> holder = pool.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
				lock.acquire(first.club());
				held.countDown();
				await(release);
				status.setRollbackOnly();
			}));
			try {
				assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
				assertThat(service.create(second.club(), second.person(), request("Cố vấn")).id()).isNotNull();
			}
			finally {
				release.countDown();
			}
			holder.get(10, TimeUnit.SECONDS);
			assertThat(service.create(first.club(), first.person(), request("Cố vấn")).id()).isNotNull();
		}
	}

	private void assertBlockedAfterChange(Fixture fixture, Runnable update, ErrorCode expected) throws Exception {
		CountDownLatch changed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch started = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(2)) {
			Future<?> writer = pool.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
				lock.acquire(fixture.club());
				update.run();
				changed.countDown();
				await(release);
			}));
			try {
				assertThat(changed.await(10, TimeUnit.SECONDS)).isTrue();
				Future<?> creator = pool.submit(() -> {
					started.countDown();
					service.create(fixture.club(), fixture.person(), request("Cố vấn"));
				});
				assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
				assertThatThrownBy(() -> creator.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				release.countDown();
				writer.get(10, TimeUnit.SECONDS);
				assertThatThrownBy(() -> creator.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
					.hasCauseInstanceOf(BusinessException.class)
					.satisfies(error -> assertThat(((BusinessException) error.getCause()).getErrorCode()).isEqualTo(expected));
			}
			finally {
				release.countDown();
			}
		}
	}

	private Fixture fixture() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, person);
		access.initializeRoles(club);
		access.assignFounder(club, person, today, term.endOn());
		return new Fixture(club, person);
	}

	private static CreateRoleRequest request(String name) {
		return new CreateRoleRequest(name, "blue", 3, "CLUB", List.of("MEM-01"));
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for test latch");
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}

	private record Fixture(UUID club, UUID person) { }
}
