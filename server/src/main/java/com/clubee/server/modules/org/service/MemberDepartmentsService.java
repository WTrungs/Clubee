package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberDepartmentsService implements MemberDepartments {

	private final MembershipQuery memberships;

	private final DepartmentRepository departments;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, String> namesOf(UUID clubId, Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		Set<UUID> wanted = Set.copyOf(accountIds);
		Map<UUID, UUID> departmentOf = memberships.findRosterByClub(clubId).stream()
			.filter(member -> member.mainDepartmentId() != null && wanted.contains(member.accountId()))
			.collect(Collectors.toMap(MembershipView::accountId, MembershipView::mainDepartmentId, (first, second) -> first));
		if (departmentOf.isEmpty()) {
			return Map.of();
		}
		Map<UUID, String> names = departments.findByClubIdAndIdIn(clubId, Set.copyOf(departmentOf.values())).stream()
			.collect(Collectors.toMap(Department::getId, Department::getName));
		return departmentOf.entrySet().stream()
			.filter(member -> names.containsKey(member.getValue()))
			.collect(Collectors.toMap(Map.Entry::getKey, member -> names.get(member.getValue())));
	}

}
