package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.text.Collator;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class DepartmentQueryService implements DepartmentQuery {

	private static final Set<PositionRole> LEADS = EnumSet.of(PositionRole.DEPARTMENT_HEAD,
		PositionRole.DEPARTMENT_VICE_HEAD);

	private final DepartmentRepository departments;
	private final PositionAssignmentRepository positions;
	private final PositionQueryService positionQueries;

	@Override
	@Transactional(readOnly = true)
	public Optional<DepartmentView> find(UUID clubId, UUID departmentId) {
		return departments.findByIdAndClubId(departmentId, clubId).map(DepartmentQueryService::view);
	}

	@Override
	@Transactional(readOnly = true)
	public List<DepartmentView> findActive(UUID clubId) {
		return departments.findByClubIdAndStatus(clubId, DepartmentStatus.ACTIVE).stream()
			.sorted(Comparator.comparing(Department::getName, Collator.getInstance(Locale.of("vi")))
				.thenComparing(Department::getId))
			.map(DepartmentQueryService::view)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<ClubDepartment> findAll(UUID clubId) {
		return departments.findByClubId(clubId).stream()
			.map(department -> new ClubDepartment(department.getId(), department.getName(),
				department.getStatus() == DepartmentStatus.CLOSED))
			.sorted(Comparator.comparing(ClubDepartment::closed)
				.thenComparing(ClubDepartment::name, Collator.getInstance(Locale.of("vi")))
				.thenComparing(ClubDepartment::id))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, PositionRole> leadsOf(UUID clubId, UUID departmentId) {
		return positions.findByClubId(clubId).stream()
			.filter(position -> LEADS.contains(position.getRole()) && departmentId.equals(position.getScopeId()))
			.filter(position -> "ACTIVE".equals(positionQueries.status(position)))
			.collect(Collectors.toMap(PositionAssignment::getAccountId, PositionAssignment::getRole,
				BinaryOperator.minBy(Comparator.naturalOrder())));
	}

	private static DepartmentView view(Department department) {
		return new DepartmentView(department.getId(), department.getName());
	}

}
