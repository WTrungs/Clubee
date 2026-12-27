package com.clubee.server.modules.term.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.TermPreparationContext;
import com.clubee.server.modules.term.api.TermPreparationContext.PreparationDepartment;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.DepartmentPlanEntryRequest;
import com.clubee.server.modules.term.dto.UpdateTermRequest;
import com.clubee.server.modules.term.entity.DepartmentPlanEntry;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TermPreparationServiceTest {

	private static final UUID CLUB = UUID.randomUUID();
	private static final UUID USER = UUID.randomUUID();
	private static final UUID DEPARTMENT = UUID.randomUUID();
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
	@Mock private TermRepository terms;
	@Mock private MembershipQuery memberships;
	@Mock private ObjectProvider<TermPreparationContext> provider;
	@Mock private TermPreparationContext context;
	@Mock private AccountDirectory accounts;
	@Mock private ClubMutationLock locks;
	private TermPreparationService service;
	private Term preparing;

	@BeforeEach
	void setUp() {
		service = new TermPreparationService(terms, memberships, provider, accounts, locks,
			Clock.fixed(Instant.parse("2026-12-25T18:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")));
		preparing = term(TermStatus.PREPARING, "Nhiệm kỳ kế tiếp");
		lenient().when(provider.getObject()).thenReturn(context);
		lenient().when(memberships.findCurrent(CLUB, USER)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), CLUB, USER, MemberStatus.ACTIVE, TODAY)));
		lenient().when(context.canManage(CLUB, USER)).thenReturn(true);
		lenient().when(context.departments(CLUB)).thenReturn(List.of(department("Truyền thông", 2)));
		lenient().when(terms.findByIdAndClubId(preparing.getId(), CLUB)).thenReturn(Optional.of(preparing));
		lenient().when(terms.findByClubIdAndStatusIn(CLUB, TermStatus.CURRENT))
			.thenReturn(Optional.of(term(TermStatus.RUNNING, "Nhiệm kỳ hiện tại")));
		lenient().when(accounts.namesOf(List.of(USER))).thenReturn(Map.of(USER, new PersonName(USER, "Người thử nghiệm")));
		lenient().when(terms.saveAndFlush(any())).thenAnswer(invocation -> {
			Term saved = invocation.getArgument(0);
			if (saved.getId() == null) ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
			else ReflectionTestUtils.setField(saved, "version", saved.getVersion() + 1);
			ReflectionTestUtils.setField(saved, "createdAt", Instant.parse("2026-12-26T00:00:00Z"));
			return saved;
		});
	}

	@Test
	void createsPreparingTermAndCopiesActiveDepartmentsWithoutChangingCurrentTerm() {
		var result = service.create(CLUB, USER, new CreateTermRequest("  Nhiệm kỳ mới  ", "2027-01-01", "2028-01-01"));
		assertThat(result.name()).isEqualTo("Nhiệm kỳ mới");
		assertThat(result.status()).isEqualTo(TermStatus.PREPARING);
		assertThat(result.createdBy().id()).isEqualTo(USER);
		assertThat(result.allowedActions()).containsExactly("EDIT");
		assertThat(result.departmentPlan()).singleElement().satisfies(entry -> {
			assertThat(entry.departmentId()).isEqualTo(DEPARTMENT);
			assertThat(entry.name()).isEqualTo("Truyền thông");
			assertThat(entry.memberCount()).isEqualTo(2);
			assertThat(entry.dropBlockedReason()).contains("2 thành viên");
		});
		verify(locks).acquire(CLUB);
	}

	@Test
	void rejectsSecondPreparingTermAndMissingRunningTerm() {
		when(terms.findByClubIdAndStatusIn(CLUB, List.of(TermStatus.PREPARING))).thenReturn(Optional.of(preparing));
		assertCode(() -> service.create(CLUB, USER, create()), ErrorCode.TERM_PREPARING_EXISTS);
		when(terms.findByClubIdAndStatusIn(CLUB, List.of(TermStatus.PREPARING))).thenReturn(Optional.empty());
		when(terms.findByClubIdAndStatusIn(CLUB, TermStatus.CURRENT)).thenReturn(Optional.empty());
		assertCode(() -> service.create(CLUB, USER, create()), ErrorCode.NO_RUNNING_TERM);
		when(terms.findByClubIdAndStatusIn(CLUB, TermStatus.CURRENT))
			.thenReturn(Optional.of(term(TermStatus.HANDING_OVER, "Đang bàn giao")));
		assertCode(() -> service.create(CLUB, USER, create()), ErrorCode.NO_RUNNING_TERM);
		verify(terms, never()).saveAndFlush(any());
	}

	@Test
	void checksMembershipAndPermissionOnServer() {
		when(context.canManage(CLUB, USER)).thenReturn(false);
		assertCode(() -> service.create(CLUB, USER, create()), ErrorCode.FORBIDDEN);
		assertCode(() -> service.update(CLUB, preparing.getId(), USER, update(null, "Tên mới")), ErrorCode.FORBIDDEN);
		assertThat(service.detail(CLUB, preparing.getId(), USER).allowedActions()).isEmpty();
		when(memberships.findCurrent(CLUB, USER)).thenReturn(Optional.empty());
		assertCode(() -> service.detail(CLUB, preparing.getId(), USER), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.create(CLUB, USER, create()), ErrorCode.NOT_A_MEMBER);
	}

	@ParameterizedTest
	@CsvSource({"AB,2027-01-01,2028-01-01,name", "Nhiệm kỳ,2027-02-30,2028-01-01,startOn",
		"Nhiệm kỳ,2027-01-01,2027-01-01,endOn", "Nhiệm kỳ,2026-01-01,2026-12-26,endOn",
		"Nhiệm kỳ,2027-01-01,2027-02-29,endOn"})
	void validatesDetailsUsingVietnamDate(String name, String start, String end, String field) {
		assertThatThrownBy(() -> service.create(CLUB, USER, new CreateTermRequest(name, start, end)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getFieldErrorKeys()).containsKey(field);
			});
	}

	@Test
	void rejectsDuplicateTermNameIgnoringCaseButAllowsOwnName() {
		when(terms.findByClubIdOrderByStartOnDesc(CLUB)).thenReturn(List.of(preparing));
		assertCode(() -> service.create(CLUB, USER,
			new CreateTermRequest(preparing.getName().toUpperCase(), "2027-01-01", "2028-01-01")), ErrorCode.VALIDATION);
		assertThat(service.update(CLUB, preparing.getId(), USER, update(null, preparing.getName())).name())
			.isEqualTo(preparing.getName());
	}

	@Test
	void resolvesLiveStructureButPreservesOverridesAndStableNewIds() {
		preparing.prepare(preparing.getName(), preparing.getStartOn(), preparing.getEndOn(),
			List.of(DepartmentPlanEntry.kept(DEPARTMENT)));
		var saved = service.update(CLUB, preparing.getId(), USER, update(List.of(
			new DepartmentPlanEntryRequest(null, DEPARTMENT, "Nội dung", "", false), fresh("Sự kiện")), null));
		String newId = saved.departmentPlan().get(1).id();
		when(context.departments(CLUB)).thenReturn(List.of(department("Truyền thông số", 3),
			new PreparationDepartment(UUID.randomUUID(), "Hậu cần", "Mô tả", true, 0)));
		var detail = service.detail(CLUB, preparing.getId(), USER);
		assertThat(detail.departmentPlan()).hasSize(3);
		assertThat(detail.departmentPlan().getFirst()).satisfies(entry -> {
			assertThat(entry.name()).isEqualTo("Nội dung");
			assertThat(entry.currentName()).isEqualTo("Truyền thông số");
			assertThat(entry.memberCount()).isEqualTo(3);
		});
		assertThat(detail.departmentPlan().get(1).id()).isEqualTo(newId);
		assertThat(detail.version()).isEqualTo(saved.version());
	}

	@Test
	void keepsOmittedActiveDepartmentsAndSkipsClosedOnes() {
		when(context.departments(CLUB)).thenReturn(List.of(department("Truyền thông", 0),
			new PreparationDepartment(UUID.randomUUID(), "Ban đã đóng", "", false, 0)));
		var result = service.update(CLUB, preparing.getId(), USER, update(List.of(), null));
		assertThat(result.departmentPlan()).singleElement().satisfies(entry -> assertThat(entry.departmentId()).isEqualTo(DEPARTMENT));
		assertThat(preparing.getDepartmentPlan()).isEmpty();
	}

	@Test
	void rejectsInvalidPlanWithoutApplyingAnyPartOfUpdate() {
		var rows = List.of(new DepartmentPlanEntryRequest(null, DEPARTMENT, "Truyền thông", "", true),
			fresh("Sự kiện"), fresh("sự kiện"),
			new DepartmentPlanEntryRequest(null, UUID.randomUUID(), "Ngoài CLB", "", false));
		assertThatThrownBy(() -> service.update(CLUB, preparing.getId(), USER, update(rows, "Tên không được lưu")))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsKeys("departmentPlan[0].dropped", "departmentPlan[2].name", "departmentPlan[3].departmentId"));
		assertThat(preparing.getName()).isEqualTo("Nhiệm kỳ kế tiếp");
		assertThat(preparing.getDepartmentPlan()).isEmpty();
		verify(terms, never()).saveAndFlush(any());
	}

	@Test
	void rejectsNamesCollidingWithOmittedDepartmentsAndDuplicateDepartmentRows() {
		assertCode(() -> service.update(CLUB, preparing.getId(), USER,
			update(List.of(fresh("truyền thông")), null)), ErrorCode.VALIDATION);
		var row = new DepartmentPlanEntryRequest(null, DEPARTMENT, "Ban khác", "", false);
		assertThatThrownBy(() -> service.update(CLUB, preparing.getId(), USER, update(List.of(row, row), null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsKey("departmentPlan[1].departmentId"));
	}

	@Test
	void enforcesPlanLimitsAndAllowsFiftyRows() {
		when(context.departments(CLUB)).thenReturn(List.of());
		var rows = IntStream.range(0, 51).mapToObj(index -> fresh("Ban " + index)).toList();
		assertCode(() -> service.update(CLUB, preparing.getId(), USER, update(rows, null)), ErrorCode.VALIDATION);
		assertCode(() -> service.update(CLUB, preparing.getId(), USER,
			update(List.of(fresh("A")), null)), ErrorCode.VALIDATION);
		assertCode(() -> service.update(CLUB, preparing.getId(), USER,
			update(List.of(new DepartmentPlanEntryRequest(null, null, "Ban hợp lệ", "X".repeat(501), false)), null)), ErrorCode.VALIDATION);
		assertThat(service.update(CLUB, preparing.getId(), USER, update(rows.subList(0, 50), null)).departmentPlan()).hasSize(50);
	}

	@Test
	void planOnlySaveDoesNotRevalidateExpiredDatesAndStillChangesVersion() {
		preparing.updatePeriod(preparing.getName(), TODAY.minusYears(2), TODAY.minusYears(1));
		var result = service.update(CLUB, preparing.getId(), USER, update(List.of(), null));
		assertThat(result.endOn()).isEqualTo(TODAY.minusYears(1));
		assertThat(result.version()).isEqualTo(1);
	}

	@Test
	void checksVersionThenStatusAndClubScope() {
		assertCode(() -> service.update(CLUB, preparing.getId(), USER,
			new UpdateTermRequest("Tên mới", null, null, null, 99L)), ErrorCode.VERSION_CONFLICT);
		Term running = term(TermStatus.RUNNING, "Đang chạy");
		when(terms.findByIdAndClubId(running.getId(), CLUB)).thenReturn(Optional.of(running));
		assertCode(() -> service.update(CLUB, running.getId(), USER, update(null, "Tên mới")), ErrorCode.TERM_NOT_EDITABLE);
		assertCode(() -> service.detail(CLUB, running.getId(), USER), ErrorCode.TERM_DETAILS_UNAVAILABLE);
		assertCode(() -> service.detail(CLUB, UUID.randomUUID(), USER), ErrorCode.TERM_NOT_FOUND);
	}

	private static CreateTermRequest create() {
		return new CreateTermRequest("Nhiệm kỳ mới", "2027-01-01", "2028-01-01");
	}

	private static UpdateTermRequest update(List<DepartmentPlanEntryRequest> plan, String name) {
		return new UpdateTermRequest(name, null, null, plan, 0L);
	}

	private static DepartmentPlanEntryRequest fresh(String name) {
		return new DepartmentPlanEntryRequest(null, null, name, "", false);
	}

	private static PreparationDepartment department(String name, int count) {
		return new PreparationDepartment(DEPARTMENT, name, "", true, count);
	}

	private static Term term(TermStatus status, String name) {
		Term term = Term.of(CLUB, name, LocalDate.of(2027, 1, 1), LocalDate.of(2028, 1, 1), status, USER);
		ReflectionTestUtils.setField(term, "id", UUID.randomUUID());
		return term;
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
