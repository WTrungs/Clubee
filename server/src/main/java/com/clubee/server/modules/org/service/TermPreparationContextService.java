package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.term.api.TermPreparationContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TermPreparationContextService implements TermPreparationContext {

	private final ClubPermissionQuery permissions;
	private final DepartmentRepository departments;
	private final MembershipQuery memberships;

	@Override
	@Transactional(readOnly = true)
	public boolean canManage(UUID clubId, UUID accountId) {
		var result = permissions.permissionsOf(clubId, accountId);
		return result.status() == ClubPermissionResult.Status.RESOLVED
			&& result.roleIdsByPermission().containsKey("TERM-01");
	}

	@Override
	@Transactional(readOnly = true)
	public List<PreparationDepartment> departments(UUID clubId) {
		var counts = memberships.findRosterByClub(clubId).stream().map(MembershipView::mainDepartmentId)
			.filter(Objects::nonNull).collect(Collectors.toMap(Function.identity(), id -> 1, Integer::sum));
		return departments.findByClubId(clubId).stream()
			.map(department -> new PreparationDepartment(department.getId(), department.getName(),
				department.getDescription(), department.getStatus() == DepartmentStatus.ACTIVE,
				counts.getOrDefault(department.getId(), 0)))
			.toList();
	}

}
