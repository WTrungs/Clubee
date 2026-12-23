package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.DepartmentTaskCounts;
import com.clubee.server.modules.org.api.DepartmentTaskQuery;
import com.clubee.server.modules.org.dto.CloseDepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentResponse;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.dto.UpdateDepartmentRequest;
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
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DepartmentService {

	private static final int NAME_MIN = 2;
	private static final int NAME_MAX = 80;
	private static final int DESCRIPTION_MAX = 500;
	private static final int REASON_MIN = 5;
	private static final int REASON_MAX = 500;
	private static final Comparator<PositionAssignment> ROLE_ORDER = Comparator
		.comparing(PositionAssignment::getRole)
		.thenComparing(PositionAssignment::getStartOn)
		.thenComparing(PositionAssignment::getId);

	private final OrgMutationAccess access;
	private final ClubPermissionQuery permissions;
	private final DepartmentRepository departments;
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;
	private final PositionQueryService positionQueries;
	private final PositionSnapshots snapshots;
	private final MembershipQuery memberships;
	private final TermApi terms;
	private final ObjectProvider<DepartmentTaskQuery> taskQueries;
	private final Clock clock;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public List<DepartmentResponse> list(UUID clubId, UUID viewerId, String status) {
		positionQueries.requireMember(clubId, viewerId);
		var wanted = DepartmentStatus.CLOSED.name().equals(status) ? DepartmentStatus.CLOSED : DepartmentStatus.ACTIVE;
		var rows = departments.findByClubIdAndStatus(clubId, wanted).stream()
			.sorted(Comparator.comparing(Department::getName, Collator.getInstance(Locale.of("vi")))
				.thenComparing(Department::getId))
			.toList();
		return responses(clubId, viewerId, rows);
	}

	@Transactional
	public DepartmentResponse create(UUID clubId, UUID actorId, DepartmentRequest request) {
		access.require(clubId, actorId, "ORG-01");
		var term = terms.findCurrent(clubId).orElseThrow(() -> new BusinessException(ErrorCode.NO_RUNNING_TERM)
			.withDetail("error.department.noRunningTerm"));
		String name = trimmed(request.name());
		String description = trimmed(request.description());
		validateDetails(clubId, null, name, description);
		var department = departments.saveAndFlush(Department.create(clubId, term.id(), name, description));
		return response(department, actorId);
	}

	@Transactional
	public DepartmentResponse update(UUID clubId, UUID actorId, UUID departmentId, UpdateDepartmentRequest request) {
		access.require(clubId, actorId, "ORG-01");
		var department = find(clubId, departmentId);
		requireVersion(request.version(), department);
		if (department.getStatus() == DepartmentStatus.CLOSED) {
			throw new BusinessException(ErrorCode.DEPARTMENT_CLOSED);
		}
		String name = trimmed(request.name());
		String description = trimmed(request.description());
		validateDetails(clubId, departmentId, name, description);
		department.change(name, description);
		return response(departments.saveAndFlush(department), actorId);
	}

	@Transactional
	public DepartmentResponse transition(UUID clubId, UUID actorId, UUID departmentId, CloseDepartmentRequest request) {
		access.require(clubId, actorId, "ORG-02");
		var department = find(clubId, departmentId);
		if (!"CLOSE".equals(request.action())) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.department.action");
		}
		requireVersion(request.version(), department);
		if (department.getStatus() == DepartmentStatus.CLOSED) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.department.alreadyClosed");
		}
		String reason = trimmed(request.reason());
		validateReason(reason);
		int members = memberCounts(clubId).getOrDefault(departmentId, 0);
		if (members > 0) {
			throw new BusinessException(ErrorCode.DEPARTMENT_NOT_EMPTY, department.getName(), members);
		}
		requireNoOpenPosition(department);
		department.close(LocalDate.now(clock), reason);
		return response(departments.saveAndFlush(department), actorId);
	}

	private Department find(UUID clubId, UUID departmentId) {
		return departments.findByIdAndClubId(departmentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DEPARTMENT_NOT_FOUND));
	}

	private static void requireVersion(Long requested, Department department) {
		if (!Objects.equals(requested, department.getVersion())) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.department.versionConflict");
		}
	}

	private void validateDetails(UUID clubId, UUID exceptId, String name, String description) {
		var errors = new LinkedHashMap<String, String>();
		if (name.length() < NAME_MIN || name.length() > NAME_MAX) {
			errors.put("name", "validation.department.name");
		} else if (nameTaken(clubId, exceptId, name)) {
			errors.put("name", "validation.department.nameTaken");
		}
		if (description.length() > DESCRIPTION_MAX) {
			errors.put("description", "validation.department.description");
		}
		if (!errors.isEmpty()) {
			var error = new BusinessException(ErrorCode.VALIDATION).withDetail("error.department.validation");
			errors.forEach(error::withFieldError);
			throw error;
		}
	}

	private boolean nameTaken(UUID clubId, UUID exceptId, String name) {
		String wanted = name.toLowerCase(Locale.ROOT);
		return departments.findByClubIdAndStatus(clubId, DepartmentStatus.ACTIVE).stream()
			.filter(department -> !department.getId().equals(exceptId))
			.anyMatch(department -> department.getName().toLowerCase(Locale.ROOT).equals(wanted));
	}

	private static void validateReason(String reason) {
		if (reason.length() < REASON_MIN) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.department.reason")
				.withFieldError("reason", "validation.department.reason.min");
		}
		if (reason.length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.department.validation")
				.withFieldError("reason", "validation.department.reason.max");
		}
	}

	private void requireNoOpenPosition(Department department) {
		var open = openPositions(department.getClubId(), Set.of(department.getId()));
		if (!open.isEmpty()) {
			String titles = open.stream().map(this::title).collect(Collectors.joining(", "));
			throw new BusinessException(ErrorCode.DEPARTMENT_HAS_POSITIONS, department.getName(), titles);
		}
	}

	private List<PositionAssignment> openPositions(UUID clubId, Set<UUID> departmentIds) {
		var today = LocalDate.now(clock);
		var termsById = terms.listByClub(clubId).stream().collect(Collectors.toMap(TermView::id, Function.identity()));
		return positions.findByClubId(clubId).stream()
			.filter(position -> position.getScopeType() == ScopeType.DEPARTMENT)
			.filter(position -> departmentIds.contains(position.getScopeId()))
			.filter(position -> isOpen(position, termsById.get(position.getTermId()), today))
			.sorted(ROLE_ORDER)
			.toList();
	}

	private static boolean isOpen(PositionAssignment position, TermView term, LocalDate today) {
		if (term != null && term.status() == TermStatus.CLOSED) {
			return false;
		}
		LocalDate last = position.getRevokedOn() == null ? position.getEndOn() : position.getRevokedOn();
		boolean untilHandover = position.getRevokedOn() == null && term != null && term.endOn().equals(last);
		return last == null || untilHandover || !last.isBefore(today) && !last.isBefore(position.getStartOn());
	}

	private String title(PositionAssignment position) {
		var role = roles.findByClubIdAndIdIn(position.getClubId(), List.of(position.getClubRoleId())).stream().findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
		var snapshot = snapshots.current(position, role);
		return "%s %s %s".formatted(snapshot.role().name(), snapshot.scope().name(), snapshot.holder().fullName());
	}

	private DepartmentResponse response(Department department, UUID viewerId) {
		return responses(department.getClubId(), viewerId, List.of(department)).getFirst();
	}

	private List<DepartmentResponse> responses(UUID clubId, UUID viewerId, List<Department> rows) {
		if (rows.isEmpty()) {
			return List.of();
		}
		var granted = permissions.permissionsOf(clubId, viewerId).roleIdsByPermission().keySet();
		boolean assigning = granted.contains("ORG-11") && canAssignStanding(clubId);
		var members = memberCounts(clubId);
		var leads = leads(clubId, viewerId, rows);
		var tasks = taskCounts(clubId, rows);
		return rows.stream().map(department -> {
			int memberCount = members.getOrDefault(department.getId(), 0);
			var counts = tasks.getOrDefault(department.getId(), DepartmentTaskCounts.NONE);
			return new DepartmentResponse(department.getId(), department.getName(), department.getDescription(),
				department.getStatus(), department.getClosedOn(), department.getCloseReason(),
				leads.getOrDefault(department.getId(), List.of()), memberCount, counts.open(), counts.overdue(),
				counts.dueSoon(), allowedActions(department, granted, assigning, memberCount), department.getVersion());
		}).toList();
	}

	private static List<String> allowedActions(Department department, Set<String> granted, boolean assigning,
			int memberCount) {
		if (department.getStatus() != DepartmentStatus.ACTIVE) {
			return List.of();
		}
		var actions = new ArrayList<String>();
		if (granted.contains("ORG-01")) {
			actions.add("EDIT");
		}
		if (granted.contains("ORG-02")) {
			actions.add("CLOSE");
		}
		if (assigning) {
			actions.add("ASSIGN_POSITION");
		}
		if (memberCount > 0 && granted.contains("MEM-10")) {
			actions.add("TRANSFER_MEMBERS");
		}
		return List.copyOf(actions);
	}

	private boolean canAssignStanding(UUID clubId) {
		return terms.findCurrent(clubId)
			.filter(term -> term.status() == TermStatus.RUNNING && !LocalDate.now(clock).isAfter(term.endOn()))
			.isPresent();
	}

	private Map<UUID, Integer> memberCounts(UUID clubId) {
		return memberships.findRosterByClub(clubId).stream()
			.map(MembershipView::mainDepartmentId)
			.filter(Objects::nonNull)
			.collect(Collectors.toMap(Function.identity(), id -> 1, Integer::sum));
	}

	private Map<UUID, List<PositionResponse>> leads(UUID clubId, UUID viewerId, List<Department> rows) {
		var active = rows.stream().filter(department -> department.getStatus() == DepartmentStatus.ACTIVE)
			.map(Department::getId).collect(Collectors.toSet());
		if (active.isEmpty()) {
			return Map.of();
		}
		return openPositions(clubId, active).stream()
			.filter(position -> !"ENDED".equals(positionQueries.status(position)))
			.collect(Collectors.groupingBy(PositionAssignment::getScopeId,
				Collectors.mapping(position -> positionQueries.response(position, viewerId, false), Collectors.toList())));
	}

	private Map<UUID, DepartmentTaskCounts> taskCounts(UUID clubId, List<Department> rows) {
		var query = taskQueries.getIfAvailable();
		return query == null ? Map.of() : query.countsOf(clubId, rows.stream().map(Department::getId).toList());
	}

	private static String trimmed(String value) {
		if (value == null) {
			return "";
		}
		int start = 0;
		int end = value.length();
		while (start < end && isSpace(value.charAt(start))) {
			start++;
		}
		while (end > start && isSpace(value.charAt(end - 1))) {
			end--;
		}
		return value.substring(start, end);
	}

	private static boolean isSpace(char character) {
		return character <= ' ' || Character.isSpaceChar(character);
	}

}
