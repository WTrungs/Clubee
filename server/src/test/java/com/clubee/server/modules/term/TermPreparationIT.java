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
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.DepartmentPlanEntryRequest;
import com.clubee.server.modules.term.dto.PreparingTermResponse;
import com.clubee.server.modules.term.dto.UpdateTermRequest;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import com.clubee.server.modules.term.service.TermPreparationService;
import com.clubee.server.modules.term.service.TermQueryService;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class TermPreparationIT {

	@Autowired private TermPreparationService service;
	@Autowired private TermQueryService query;
	@Autowired private TermApi terms;
	@Autowired private TermRepository termRepository;
	@Autowired private MembershipRepository memberships;
	@Autowired private DepartmentRepository departments;
	@Autowired private AccountRepository accounts;
	@Autowired private ClubAccess access;
	@Autowired private JdbcTemplate jdbc;

	@Test
	void persistsPlanAndReadsItInAnotherTransactionWithoutChangingCurrentStructure() {
		var fixture = fixture();
		var old = terms.findCurrent(fixture.club()).orElseThrow();
		var created = service.create(fixture.club(), fixture.actor(), create());
		assertThat(created.status()).isEqualTo(TermStatus.PREPARING);
		assertThat(created.createdBy().fullName()).isEqualTo("Người thử nhiệm kỳ");
		assertThat(terms.hasPreparing(fixture.club())).isTrue();
		assertThat(query.list(fixture.club(), fixture.actor()).getFirst().allowedActions())
			.containsExactly("EDIT", "VIEW_DETAILS");
		var saved = update(fixture, created, List.of(
			new DepartmentPlanEntryRequest(null, fixture.department(), "Truyền thông mới", "Đề xuất mới", false),
			new DepartmentPlanEntryRequest(null, null, "Sự kiện", "Ban mới", false)));
		assertThat(saved.version()).isEqualTo(created.version() + 1);
		assertThat(service.detail(fixture.club(), created.id(), fixture.actor())).isEqualTo(saved);
		assertThat(departments.findByIdAndClubId(fixture.department(), fixture.club()).orElseThrow().getName())
			.isEqualTo("Truyền thông");
		assertThat(departments.findByClubId(fixture.club())).hasSize(1);
		assertThat(terms.findCurrent(fixture.club())).contains(old);
		assertThat(jdbc.queryForObject("select count(*) from position_assignment where club_id = ?", Long.class, fixture.club()))
			.isEqualTo(1L);
		var noChange = update(fixture, saved, saved.departmentPlan().stream().map(entry ->
			new DepartmentPlanEntryRequest(entry.id(), entry.departmentId(), entry.name(), entry.description(), entry.dropped())).toList());
		assertThat(noChange.version()).isEqualTo(saved.version() + 1);
		assertThat(noChange.departmentPlan().get(1).id()).isEqualTo(saved.departmentPlan().get(1).id());
	}

	@Test
	void followsLiveStructureAndCountsWhileKeepingUserOverrides() {
		var fixture = fixture();
		var created = service.create(fixture.club(), fixture.actor(), create());
		var saved = update(fixture, created, List.of(
			new DepartmentPlanEntryRequest(null, fixture.department(), "Nội dung", "", false)));
		var department = departments.findByIdAndClubId(fixture.department(), fixture.club()).orElseThrow();
		department.change("Truyền thông số", "Mô tả cơ cấu mới");
		departments.saveAndFlush(department);
		var current = terms.findCurrent(fixture.club()).orElseThrow();
		var added = departments.saveAndFlush(Department.create(fixture.club(), current.id(), "Hậu cần", ""));
		memberships.saveAndFlush(Membership.of(fixture.club(), UUID.randomUUID(), MemberStatus.ON_LEAVE,
			current.startOn(), null, fixture.department()));
		var fresh = service.detail(fixture.club(), created.id(), fixture.actor());
		assertThat(fresh.version()).isEqualTo(saved.version());
		assertThat(fresh.departmentPlan()).hasSize(2);
		assertThat(fresh.departmentPlan().getFirst()).satisfies(entry -> {
			assertThat(entry.name()).isEqualTo("Nội dung");
			assertThat(entry.description()).isEqualTo("Mô tả cơ cấu mới");
			assertThat(entry.currentName()).isEqualTo("Truyền thông số");
			assertThat(entry.memberCount()).isEqualTo(1);
		});
		added.close(LocalDate.now(ClockConfig.ZONE), "Không còn hoạt động");
		departments.saveAndFlush(added);
		assertThat(service.detail(fixture.club(), created.id(), fixture.actor()).departmentPlan()).hasSize(1);
	}

	@Test
	void rejectsInvalidWriteAtomicallyAndAllowsDroppingOnlyEmptyDepartments() {
		var fixture = fixture();
		var created = service.create(fixture.club(), fixture.actor(), create());
		memberships.saveAndFlush(Membership.of(fixture.club(), UUID.randomUUID(), MemberStatus.ACTIVE,
			LocalDate.now(ClockConfig.ZONE), null, fixture.department()));
		var request = new UpdateTermRequest("Tên không được lưu", null, null,
			List.of(new DepartmentPlanEntryRequest(null, fixture.department(), "Truyền thông", "", true)), created.version());
		assertCode(() -> service.update(fixture.club(), created.id(), fixture.actor(), request), ErrorCode.VALIDATION);
		assertThat(service.detail(fixture.club(), created.id(), fixture.actor()).name()).isEqualTo(created.name());
		assertThat(service.detail(fixture.club(), created.id(), fixture.actor()).version()).isEqualTo(created.version());
		var empty = departments.saveAndFlush(Department.create(fixture.club(),
			terms.findCurrent(fixture.club()).orElseThrow().id(), "Kỷ yếu", ""));
		var saved = update(fixture, created, List.of(new DepartmentPlanEntryRequest(null, empty.getId(), "Kỷ yếu", "", true)));
		assertThat(saved.departmentPlan()).anySatisfy(entry -> {
			assertThat(entry.departmentId()).isEqualTo(empty.getId());
			assertThat(entry.dropped()).isTrue();
		});
		assertThat(departments.findByIdAndClubId(empty.getId(), fixture.club()).orElseThrow().getStatus().name()).isEqualTo("ACTIVE");
	}

	@Test
	void enforcesRealPermissionsAndClubScope() {
		var fixture = fixture();
		UUID reader = UUID.randomUUID();
		memberships.saveAndFlush(Membership.of(fixture.club(), reader, MemberStatus.ON_LEAVE,
			LocalDate.now(ClockConfig.ZONE), null, null));
		assertCode(() -> service.create(fixture.club(), reader, create()), ErrorCode.FORBIDDEN);
		var created = service.create(fixture.club(), fixture.actor(), create());
		assertThat(service.detail(fixture.club(), created.id(), reader).allowedActions()).isEmpty();
		assertCode(() -> service.update(fixture.club(), created.id(), reader,
			new UpdateTermRequest("Tên khác", null, null, null, created.version())), ErrorCode.FORBIDDEN);
		assertCode(() -> service.detail(fixture.club(), created.id(), UUID.randomUUID()), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.detail(fixture.club(), UUID.randomUUID(), reader), ErrorCode.TERM_NOT_FOUND);
		var other = fixture();
		assertCode(() -> service.detail(other.club(), created.id(), other.actor()), ErrorCode.TERM_NOT_FOUND);
	}

	@Test
	void databaseRejectsSecondPreparingTermEvenWithoutService() {
		var fixture = fixture();
		service.create(fixture.club(), fixture.actor(), create());
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		assertThatThrownBy(() -> termRepository.saveAndFlush(Term.of(fixture.club(), "Kỳ trùng trạng thái",
			today.plusDays(1), today.plusYears(2), TermStatus.PREPARING, fixture.actor())))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void simultaneousCreatesProduceOnlyOnePreparingTerm() throws Exception {
		var fixture = fixture();
		var outcomes = race(() -> outcome(() -> service.create(fixture.club(), fixture.actor(), create())));
		assertThat(outcomes).containsExactlyInAnyOrder("OK", "TERM_PREPARING_EXISTS");
		assertThat(jdbc.queryForObject("select count(*) from term where club_id = ? and status = 'PREPARING'",
			Long.class, fixture.club())).isEqualTo(1L);
	}

	@Test
	void simultaneousUpdatesCannotOverwriteTheSameVersion() throws Exception {
		var fixture = fixture();
		var created = service.create(fixture.club(), fixture.actor(), create());
		var outcomes = race(() -> outcome(() -> service.update(fixture.club(), created.id(), fixture.actor(),
			new UpdateTermRequest("Tên cập nhật", null, null, null, created.version()))));
		assertThat(outcomes).containsExactlyInAnyOrder("OK", "VERSION_CONFLICT");
		assertThat(service.detail(fixture.club(), created.id(), fixture.actor()).version()).isEqualTo(created.version() + 1);
	}

	private Fixture fixture() {
		UUID club = UUID.randomUUID();
		Account actor = Account.register(UUID.randomUUID() + "@term.test", "Người thử nhiệm kỳ", "unused-test-password-hash");
		actor.activate();
		actor = accounts.saveAndFlush(actor);
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		memberships.saveAndFlush(Membership.founder(club, actor.getId(), today));
		var current = terms.startFirstTerm(club, today, actor.getId());
		access.initializeRoles(club);
		access.assignFounder(club, actor.getId(), today, current.endOn());
		var department = departments.saveAndFlush(Department.create(club, current.id(), "Truyền thông", ""));
		return new Fixture(club, actor.getId(), department.getId());
	}

	private PreparingTermResponse update(Fixture fixture, PreparingTermResponse term, List<DepartmentPlanEntryRequest> plan) {
		return service.update(fixture.club(), term.id(), fixture.actor(), new UpdateTermRequest(null, null, null, plan, term.version()));
	}

	private static CreateTermRequest create() {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		return new CreateTermRequest("Nhiệm kỳ kế tiếp", today.plusYears(1).toString(), today.plusYears(2).toString());
	}

	private static List<String> race(Callable<String> operation) throws Exception {
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			Callable<String> task = () -> {
				ready.countDown();
				if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Race start timed out");
				return operation.call();
			};
			var first = executor.submit(task);
			var second = executor.submit(task);
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
		}
	}

	private static String outcome(Runnable call) {
		try {
			call.run();
			return "OK";
		} catch (BusinessException error) {
			return error.getErrorCode().name();
		}
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

	private record Fixture(UUID club, UUID actor, UUID department) {
	}

}
