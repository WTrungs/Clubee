package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DepartmentQueryServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

	private final UUID clubId = UUID.randomUUID();
	private final UUID termId = UUID.randomUUID();
	private final UUID departmentId = UUID.randomUUID();
	@Mock private DepartmentRepository departments;
	@Mock private PositionAssignmentRepository positions;
	@Mock private PositionQueryService positionQueries;
	@InjectMocks private DepartmentQueryService service;

	@Test
	void activeDepartmentsAreSortedByVietnameseName() {
		var support = department("Hậu cần");
		var external = department("Đối ngoại");
		when(departments.findByClubIdAndStatus(clubId, DepartmentStatus.ACTIVE)).thenReturn(List.of(support, external));
		assertThat(service.findActive(clubId)).containsExactly(new DepartmentView(external.getId(), "Đối ngoại"),
			new DepartmentView(support.getId(), "Hậu cần"));
	}

	@Test
	void leadsAreHeadsAndVicesInOfficeAndTheHigherRoleWins() {
		UUID both = UUID.randomUUID();
		UUID vice = UUID.randomUUID();
		var upcoming = position(UUID.randomUUID(), PositionRole.DEPARTMENT_HEAD, departmentId, "UPCOMING");
		var ended = position(UUID.randomUUID(), PositionRole.DEPARTMENT_HEAD, departmentId, "ENDED");
		var elsewhere = position(UUID.randomUUID(), PositionRole.DEPARTMENT_HEAD, UUID.randomUUID(), "ACTIVE");
		var custom = PositionAssignment.assigned(clubId, UUID.randomUUID(), role(null), departmentId, TODAY,
			TODAY.plusDays(9), UUID.randomUUID(), termId, null);
		var stored = List.of(position(both, PositionRole.DEPARTMENT_VICE_HEAD, departmentId, "ACTIVE"),
			position(both, PositionRole.DEPARTMENT_HEAD, departmentId, "ACTIVE"),
			position(vice, PositionRole.DEPARTMENT_VICE_HEAD, departmentId, "ACTIVE"), upcoming, ended, elsewhere, custom);
		when(positions.findByClubId(clubId)).thenReturn(stored);
		assertThat(service.leadsOf(clubId, departmentId)).isEqualTo(Map.of(both, PositionRole.DEPARTMENT_HEAD, vice,
			PositionRole.DEPARTMENT_VICE_HEAD));
		verify(positionQueries, never()).status(elsewhere);
	}

	private Department department(String name) {
		var department = Department.create(clubId, termId, name, "");
		ReflectionTestUtils.setField(department, "id", UUID.randomUUID());
		return department;
	}

	private PositionAssignment position(UUID person, PositionRole kind, UUID scopeId, String status) {
		var position = PositionAssignment.assigned(clubId, person, role(kind), scopeId, TODAY, TODAY.plusDays(9),
			UUID.randomUUID(), termId, null);
		lenient().when(positionQueries.status(position)).thenReturn(status);
		return position;
	}

	private ClubRole role(PositionRole kind) {
		var role = kind == null ? ClubRole.custom(clubId, "Cố vấn", 4, ScopeType.DEPARTMENT, "blue", UUID.randomUUID())
			: ClubRole.template(clubId, kind, 3, ScopeType.DEPARTMENT, "teal");
		ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
		return role;
	}

}
