package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.DepartmentTaskCounts;
import com.clubee.server.modules.org.api.DepartmentTaskQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.dto.CloseDepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentResponse;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.dto.PositionSnapshot;
import com.clubee.server.modules.org.dto.UpdateDepartmentRequest;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
	private static final String LONG_TEXT = "a".repeat(501);

	private final UUID clubId = UUID.randomUUID();
	private final UUID actorId = UUID.randomUUID();
	private final UUID termId = UUID.randomUUID();
	private final Clock clock = Clock.fixed(Instant.parse("2026-12-23T03:00:00Z"), ZoneOffset.ofHours(7));
	@Mock private OrgMutationAccess access;
	@Mock private ClubPermissionQuery permissions;
	@Mock private DepartmentRepository departments;
	@Mock private PositionAssignmentRepository positions;
	@Mock private ClubRoleRepository roles;
	@Mock private PositionQueryService positionQueries;
	@Mock private PositionSnapshots snapshots;
	@Mock private MembershipQuery memberships;
	@Mock private TermApi terms;
	@Mock private ObjectProvider<DepartmentTaskQuery> taskQueries;
	private DepartmentService service;

	@BeforeEach
	void setup() {
		service = new DepartmentService(access, permissions, departments, positions, roles, positionQueries, snapshots,
			memberships, terms, taskQueries, clock);
		lenient().when(departments.saveAndFlush(any())).thenAnswer(invocation -> {
			Department department = invocation.getArgument(0);
			if (department.getId() == null) {
				ReflectionTestUtils.setField(department, "id", UUID.randomUUID());
			}
			return department;
		});
		grant();
		term(TermStatus.RUNNING, TODAY.plusMonths(6));
	}

	@Test
	void permissionIsCheckedBeforeAnyDepartmentIsRead() {
		doThrow(new BusinessException(ErrorCode.FORBIDDEN)).when(access).require(any(), any(), any());
		assertThat(error(() -> service.create(clubId, actorId, new DepartmentRequest("", ""))).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);
		assertThat(error(() -> service.update(clubId, actorId, UUID.randomUUID(), new UpdateDepartmentRequest("", "", 0L)))
			.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
		assertThat(error(() -> close(UUID.randomUUID(), 0L, "")).getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
		verify(access, times(2)).require(clubId, actorId, "ORG-01");
		verify(access).require(clubId, actorId, "ORG-02");
		verifyNoInteractions(departments, terms);
	}

	@Test
	void listRequiresMembershipOnly() {
		doThrow(new BusinessException(ErrorCode.NOT_A_MEMBER)).when(positionQueries).requireMember(clubId, actorId);
		assertThat(error(() -> service.list(clubId, actorId, null)).getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER);
		verifyNoInteractions(departments, access);
	}

	@Test
	void createNeedsACurrentTermBeforeValidatingFields() {
		when(terms.findCurrent(clubId)).thenReturn(Optional.empty());
		var error = error(() -> service.create(clubId, actorId, new DepartmentRequest("", LONG_TEXT)));
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NO_RUNNING_TERM);
		assertThat(error.getDetailKey()).isEqualTo("error.department.noRunningTerm");
		verifyNoInteractions(departments);
	}

	@Test
	void createReportsEveryInvalidField() {
		for (String name : new String[] {null, " a ", "a".repeat(81)}) {
			var error = error(() -> service.create(clubId, actorId, new DepartmentRequest(name, LONG_TEXT)));
			assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
			assertThat(error.getDetailKey()).isEqualTo("error.department.validation");
			assertThat(error.getFieldErrorKeys()).containsOnly(Map.entry("name", "validation.department.name"),
				Map.entry("description", "validation.department.description"));
		}
		verify(departments, never()).saveAndFlush(any());
	}

	@Test
	void createTrimsFieldsAndBindsTheCurrentTerm() {
		grant("ORG-01", "ORG-02");
		var created = service.create(clubId, actorId, new DepartmentRequest("  Truyền thông ", null));
		assertThat(created.name()).isEqualTo("Truyền thông");
		assertThat(created.description()).isEmpty();
		assertThat(created.status()).isEqualTo(DepartmentStatus.ACTIVE);
		assertThat(created.closedOn()).isNull();
		assertThat(created.closeReason()).isNull();
		assertThat(created.leads()).isEmpty();
		assertThat(created.memberCount()).isZero();
		assertThat(created.allowedActions()).containsExactly("EDIT", "CLOSE");
		verify(departments).saveAndFlush(argThat(row -> row.getTermId().equals(termId)
			&& row.getClubId().equals(clubId)));
	}

	@Test
	void nameMustDifferFromActiveDepartmentsIgnoringCaseButNotAccents() {
		stored("Hậu Cần");
		var error = error(() -> service.create(clubId, actorId, new DepartmentRequest(" hẬU cần ", "")));
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		assertThat(error.getFieldErrorKeys()).containsOnly(Map.entry("name", "validation.department.nameTaken"));
		assertThat(service.create(clubId, actorId, new DepartmentRequest("Hau can", "")).name()).isEqualTo("Hau can");
		verify(departments, never()).findByClubIdAndStatus(clubId, DepartmentStatus.CLOSED);
	}

	@Test
	void unicodeSpacesAroundTextAreIgnored() {
		var department = stored("Nội dung");
		find(department);
		assertThat(error(() -> service.create(clubId, actorId, new DepartmentRequest("\u00a0Nội dung\u2003", "")))
			.getFieldErrorKeys()).containsOnly(Map.entry("name", "validation.department.nameTaken"));
		assertThat(error(() -> service.create(clubId, actorId, new DepartmentRequest("\u3000\u3000\u3000", "")))
			.getFieldErrorKeys()).containsOnly(Map.entry("name", "validation.department.name"));
		assertThat(error(() -> close(department.getId(), 0L, "\u2003".repeat(5))).getFieldErrorKeys())
			.containsOnly(Map.entry("reason", "validation.department.reason.min"));
	}

	@Test
	void updateChecksExistenceThenVersionThenStatusThenFields() {
		var closed = department("Kỹ thuật", 2);
		closed.close(TODAY, "Không còn hoạt động");
		find(closed);
		assertThat(error(() -> update(UUID.randomUUID(), "", 9L)).getErrorCode()).isEqualTo(ErrorCode.DEPARTMENT_NOT_FOUND);
		for (Long version : new Long[] {null, 1L}) {
			var conflict = error(() -> update(closed.getId(), "", version));
			assertThat(conflict.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
			assertThat(conflict.getDetailKey()).isEqualTo("error.department.versionConflict");
		}
		assertThat(error(() -> update(closed.getId(), "", 2L)).getErrorCode()).isEqualTo(ErrorCode.DEPARTMENT_CLOSED);
		var active = department("Nội dung", 0);
		find(active);
		assertThat(error(() -> update(active.getId(), "", 0L)).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		assertThat(active.getName()).isEqualTo("Nội dung");
	}

	@Test
	void updateMayKeepItsOwnNameButNotTakeAnother() {
		var content = department("Nội dung", 0);
		var support = department("Hậu cần", 0);
		when(departments.findByClubIdAndStatus(clubId, DepartmentStatus.ACTIVE)).thenReturn(List.of(content, support));
		find(content);
		assertThat(error(() -> update(content.getId(), "HẬU CẦN", 0L)).getFieldErrorKeys())
			.containsEntry("name", "validation.department.nameTaken");
		var updated = service.update(clubId, actorId, content.getId(),
			new UpdateDepartmentRequest("NỘI DUNG", " Viết bài ", 0L));
		assertThat(updated.name()).isEqualTo("NỘI DUNG");
		assertThat(updated.description()).isEqualTo("Viết bài");
	}

	@Test
	void closingChecksActionVersionStatusAndReasonInOrder() {
		var closed = department("Kỹ thuật", 1);
		closed.close(TODAY, "Không còn hoạt động");
		find(closed);
		assertThat(error(() -> close(UUID.randomUUID(), 0L, "")).getErrorCode()).isEqualTo(ErrorCode.DEPARTMENT_NOT_FOUND);
		var action = error(() -> service.transition(clubId, actorId, closed.getId(),
			new CloseDepartmentRequest("REOPEN", "", 9L)));
		assertThat(action.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		assertThat(action.getDetailKey()).isEqualTo("error.department.action");
		assertThat(error(() -> close(closed.getId(), 0L, "")).getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
		var again = error(() -> close(closed.getId(), 1L, ""));
		assertThat(again.getErrorCode()).isEqualTo(ErrorCode.INVALID_TRANSITION);
		assertThat(again.getDetailKey()).isEqualTo("error.department.alreadyClosed");

		var active = department("Nội dung", 0);
		find(active);
		for (String reason : new String[] {null, "  abcd  "}) {
			assertThat(error(() -> close(active.getId(), 0L, reason)).getFieldErrorKeys())
				.containsOnly(Map.entry("reason", "validation.department.reason.min"));
		}
		assertThat(error(() -> close(active.getId(), 0L, LONG_TEXT)).getFieldErrorKeys())
			.containsOnly(Map.entry("reason", "validation.department.reason.max"));
		verifyNoInteractions(memberships, positions);
	}

	@Test
	void departmentWithMembersCannotCloseEvenIfTheyAreOnLeaveOrOnProbation() {
		var department = department("Nội dung", 0);
		find(department);
		roster(department.getId(), MemberStatus.ON_LEAVE, MemberStatus.PROBATION);
		var error = error(() -> close(department.getId(), 0L, "Sáp nhập hai ban"));
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.DEPARTMENT_NOT_EMPTY);
		assertThat(error.getArgs()).containsExactly("Nội dung", 2);
		verifyNoInteractions(positions);
	}

	@Test
	void openPositionsBlockClosingEvenWhenTheHolderIsNoLongerEligible() {
		var department = department("Nội dung", 0);
		find(department);
		var custom = ClubRole.custom(clubId, "Cố vấn", 4, ScopeType.DEPARTMENT, "blue", actorId);
		var advisor = position(department, custom, TODAY.plusDays(3), TODAY.plusDays(9), "Trần Cố Vấn");
		var head = position(department, role(PositionRole.DEPARTMENT_HEAD), TODAY.minusDays(9), TODAY.plusDays(9),
			"Lê Trưởng Ban");
		when(positions.findByClubId(clubId)).thenReturn(List.of(advisor, head));
		lenient().when(positionQueries.status(any())).thenReturn("ENDED");
		var error = error(() -> close(department.getId(), 0L, "Sáp nhập hai ban"));
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.DEPARTMENT_HAS_POSITIONS);
		assertThat(error.getArgs()).containsExactly("Nội dung",
			"Trưởng ban Nội dung Lê Trưởng Ban, Cố vấn Nội dung Trần Cố Vấn");
		assertThat(department.getStatus()).isEqualTo(DepartmentStatus.ACTIVE);
	}

	@Test
	void positionLastingToTheEndOfAnOverdueTermStillBlocksClosing() {
		term(TermStatus.HANDING_OVER, TODAY.minusDays(1));
		var department = department("Nội dung", 0);
		find(department);
		var head = position(department, role(PositionRole.DEPARTMENT_HEAD), TODAY.minusDays(90), TODAY.minusDays(1),
			"Lê Trưởng Ban");
		when(positions.findByClubId(clubId)).thenReturn(List.of(head));
		assertThat(error(() -> close(department.getId(), 0L, "Sáp nhập hai ban")).getErrorCode())
			.isEqualTo(ErrorCode.DEPARTMENT_HAS_POSITIONS);
	}

	@Test
	void finishedPositionsAndOtherDepartmentsDoNotBlockClosing() {
		grant("ORG-02", "ORG-11", "MEM-10");
		var department = department("Nội dung", 0);
		var other = department("Hậu cần", 0);
		find(department);
		var head = role(PositionRole.DEPARTMENT_HEAD);
		var expired = position(department, head, TODAY.minusDays(9), TODAY.minusDays(1), "Người hết hạn");
		var revoked = position(department, head, TODAY.minusDays(9), TODAY.plusDays(9), "Người bị thu hồi");
		revoked.revoke(TODAY.minusDays(1), clock.instant(), "Bàn giao");
		var canceled = position(department, head, TODAY.plusDays(5), TODAY.plusDays(9), "Người chưa nhận việc");
		canceled.revoke(TODAY.plusDays(4), clock.instant(), "Hủy phân công");
		var elsewhere = position(other, head, TODAY.minusDays(9), TODAY.plusDays(9), "Người ban khác");
		when(positions.findByClubId(clubId)).thenReturn(List.of(expired, revoked, canceled, elsewhere));
		roster(other.getId(), MemberStatus.ACTIVE);

		var closed = service.transition(clubId, actorId, department.getId(),
			new CloseDepartmentRequest("CLOSE", " Sáp nhập hai ban ", 0L));
		assertThat(closed.status()).isEqualTo(DepartmentStatus.CLOSED);
		assertThat(closed.closedOn()).isEqualTo(TODAY);
		assertThat(closed.closeReason()).isEqualTo("Sáp nhập hai ban");
		assertThat(closed.leads()).isEmpty();
		assertThat(closed.allowedActions()).isEmpty();
	}

	@Test
	void positionsOfAClosedTermDoNotBlockClosing() {
		var oldTerm = new TermView(UUID.randomUUID(), clubId, "Cũ", TODAY.minusYears(1), TODAY.plusDays(9), TermStatus.CLOSED);
		when(terms.listByClub(clubId)).thenReturn(List.of(oldTerm));
		var department = department("Nội dung", 0);
		find(department);
		var role = role(PositionRole.DEPARTMENT_HEAD);
		when(positions.findByClubId(clubId)).thenReturn(List.of(PositionAssignment.assigned(clubId, UUID.randomUUID(), role,
			department.getId(), TODAY.minusDays(9), TODAY.plusDays(9), actorId, oldTerm.id(), null)));
		assertThat(close(department.getId(), 0L, "Sáp nhập hai ban").status()).isEqualTo(DepartmentStatus.CLOSED);
	}

	@Test
	void actionsFollowEachPermissionSeparately() {
		var department = stored("Nội dung");
		roster(department.getId(), MemberStatus.ACTIVE);
		grant("ORG-01");
		assertThat(only().allowedActions()).containsExactly("EDIT");
		grant("ORG-02");
		assertThat(only().allowedActions()).containsExactly("CLOSE");
		grant("ORG-01", "ORG-02", "ORG-11", "MEM-10");
		assertThat(only().allowedActions()).containsExactly("EDIT", "CLOSE", "ASSIGN_POSITION", "TRANSFER_MEMBERS");
		term(TermStatus.HANDING_OVER, TODAY.plusDays(9));
		assertThat(only().allowedActions()).containsExactly("EDIT", "CLOSE", "TRANSFER_MEMBERS");
		term(TermStatus.RUNNING, TODAY.minusDays(1));
		assertThat(only().allowedActions()).containsExactly("EDIT", "CLOSE", "TRANSFER_MEMBERS");
		term(TermStatus.RUNNING, TODAY);
		roster(UUID.randomUUID(), MemberStatus.ACTIVE);
		assertThat(only().allowedActions()).containsExactly("EDIT", "CLOSE", "ASSIGN_POSITION");
		when(permissions.permissionsOf(clubId, actorId))
			.thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.NO_CURRENT_TERM, Map.of()));
		assertThat(only().allowedActions()).isEmpty();
	}

	@Test
	void listSortsByVietnameseNameAndCountsMembersWithOneRosterQuery() {
		var second = department("Đối ngoại", 0);
		var third = department("Hậu cần", 0);
		var first = department("Ấn phẩm", 0);
		when(departments.findByClubIdAndStatus(clubId, DepartmentStatus.ACTIVE)).thenReturn(List.of(third, second, first));
		roster(second.getId(), MemberStatus.PROBATION, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE);
		var rows = service.list(clubId, actorId, "UNKNOWN");
		assertThat(rows).extracting(DepartmentResponse::name).containsExactly("Ấn phẩm", "Đối ngoại", "Hậu cần");
		assertThat(rows).extracting(DepartmentResponse::memberCount).containsExactly(0, 3, 0);
		verify(memberships).findRosterByClub(clubId);
	}

	@Test
	void closedListReadsClosedDepartments() {
		var closed = department("Kỹ thuật", 1);
		closed.close(TODAY.minusDays(1), "Không còn hoạt động");
		when(departments.findByClubIdAndStatus(clubId, DepartmentStatus.CLOSED)).thenReturn(List.of(closed));
		assertThat(service.list(clubId, actorId, "CLOSED")).singleElement().satisfies(row -> {
			assertThat(row.closedOn()).isEqualTo(TODAY.minusDays(1));
			assertThat(row.closeReason()).isEqualTo("Không còn hoạt động");
			assertThat(row.leads()).isEmpty();
		});
		verifyNoInteractions(positions);
	}

	@Test
	void leadsAreCurrentOrUpcomingPositionsOrderedByRole() {
		var department = stored("Nội dung");
		var custom = ClubRole.custom(clubId, "Cố vấn", 4, ScopeType.DEPARTMENT, "blue", actorId);
		var advisor = position(department, custom, TODAY.minusDays(9), TODAY.plusDays(9), "Cố vấn");
		var vice = position(department, role(PositionRole.DEPARTMENT_VICE_HEAD), TODAY.minusDays(9), TODAY.plusDays(9), "Phó");
		var next = position(department, role(PositionRole.DEPARTMENT_HEAD), TODAY.plusDays(5), TODAY.plusDays(9), "Sắp nhận");
		var head = position(department, role(PositionRole.DEPARTMENT_HEAD), TODAY.minusDays(9), TODAY.plusDays(4), "Trưởng");
		var moved = position(department, role(PositionRole.DEPARTMENT_HEAD), TODAY.minusDays(8), TODAY.plusDays(4), "Đã chuyển");
		when(positions.findByClubId(clubId)).thenReturn(List.of(advisor, vice, next, head, moved));
		when(positionQueries.status(any())).thenAnswer(invocation -> invocation.getArgument(0) == moved ? "ENDED"
			: invocation.getArgument(0) == next ? "UPCOMING" : "ACTIVE");
		var responses = Stream.of(advisor, vice, next, head)
			.collect(Collectors.toMap(Function.identity(), position -> mock(PositionResponse.class)));
		when(positionQueries.response(any(), eq(actorId), eq(false)))
			.thenAnswer(invocation -> responses.get(invocation.<PositionAssignment>getArgument(0)));
		assertThat(only().leads()).containsExactly(responses.get(head), responses.get(next), responses.get(vice),
			responses.get(advisor));
	}

	@Test
	void taskCountsAreZeroUntilTheTaskModuleProvidesThem() {
		var department = stored("Nội dung");
		assertThat(only()).extracting(DepartmentResponse::openTaskCount, DepartmentResponse::overdueTaskCount,
			DepartmentResponse::dueSoonTaskCount).containsExactly(0, 0, 0);
		DepartmentTaskQuery query = mock();
		when(taskQueries.getIfAvailable()).thenReturn(query);
		when(query.countsOf(clubId, List.of(department.getId())))
			.thenReturn(Map.of(department.getId(), new DepartmentTaskCounts(5, 2, 1)));
		assertThat(only()).extracting(DepartmentResponse::openTaskCount, DepartmentResponse::overdueTaskCount,
			DepartmentResponse::dueSoonTaskCount).containsExactly(5, 2, 1);
	}

	private DepartmentResponse only() {
		return service.list(clubId, actorId, "ACTIVE").getFirst();
	}

	private DepartmentResponse update(UUID departmentId, String name, Long version) {
		return service.update(clubId, actorId, departmentId, new UpdateDepartmentRequest(name, "", version));
	}

	private DepartmentResponse close(UUID departmentId, Long version, String reason) {
		return service.transition(clubId, actorId, departmentId, new CloseDepartmentRequest("CLOSE", reason, version));
	}

	private static BusinessException error(ThrowingCallable call) {
		return catchThrowableOfType(BusinessException.class, call);
	}

	private void grant(String... codes) {
		lenient().when(permissions.permissionsOf(clubId, actorId)).thenReturn(new ClubPermissionResult(
			ClubPermissionResult.Status.RESOLVED,
			Stream.of(codes).collect(Collectors.toMap(Function.identity(), code -> Set.of(UUID.randomUUID())))));
	}

	private void term(TermStatus status, LocalDate endOn) {
		var term = new TermView(termId, clubId, "Nhiệm kỳ", TODAY.minusMonths(6), endOn, status);
		lenient().when(terms.findCurrent(clubId)).thenReturn(Optional.of(term));
		lenient().when(terms.listByClub(clubId)).thenReturn(List.of(term));
	}

	private void roster(UUID departmentId, MemberStatus... statuses) {
		when(memberships.findRosterByClub(clubId)).thenReturn(Stream.of(statuses).map(status -> new MembershipView(
			UUID.randomUUID(), clubId, UUID.randomUUID(), status, TODAY.minusDays(30), departmentId)).toList());
	}

	private Department stored(String name) {
		var department = department(name, 0);
		when(departments.findByClubIdAndStatus(clubId, DepartmentStatus.ACTIVE)).thenReturn(List.of(department));
		return department;
	}

	private void find(Department department) {
		lenient().when(departments.findByIdAndClubId(department.getId(), clubId)).thenReturn(Optional.of(department));
	}

	private Department department(String name, long version) {
		var department = Department.create(clubId, termId, name, "");
		ReflectionTestUtils.setField(department, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(department, "version", version);
		return department;
	}

	private ClubRole role(PositionRole kind) {
		var role = ClubRole.template(clubId, kind, 3, ScopeType.DEPARTMENT, "teal");
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return role;
	}

	private PositionAssignment position(Department department, ClubRole role, LocalDate startOn, LocalDate endOn,
			String holder) {
		if (role.getId() == null) {
			ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		}
		UUID person = UUID.randomUUID();
		var position = PositionAssignment.assigned(clubId, person, role, department.getId(), startOn, endOn, actorId,
			termId, null);
		ReflectionTestUtils.setField(position, "id", UUID.randomUUID());
		lenient().when(roles.findByClubIdAndIdIn(clubId, List.of(role.getId()))).thenReturn(List.of(role));
		lenient().when(snapshots.current(position, role)).thenReturn(new PositionSnapshot(
			new PositionResponse.RoleRef(role.getId(), role.getName(), role.getColor(), role.getLevel(), role.getTemplateKey()),
			new PositionResponse.Scope(ScopeType.DEPARTMENT, department.getId(), department.getName()),
			new PersonName(person, holder), new PersonName(actorId, "Chủ nhiệm")));
		return position;
	}

}
