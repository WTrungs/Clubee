package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.account.api.AccountProfileQuery;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.org.api.StandingPositions;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberContexts {

	private final AccountProfileQuery profiles;

	private final DepartmentQuery departments;

	private final StandingPositions positions;

	private final ClubAccess access;

	MemberContext load(RosterViewer viewer, Collection<UUID> accountIds) {
		Map<UUID, List<StandingPosition>> open = positions.findOpen(viewer.clubId()).stream()
			.collect(Collectors.groupingBy(StandingPosition::accountId));
		Set<UUID> contacts = new HashSet<>();
		Set<UUID> students = new HashSet<>();
		open.getOrDefault(viewer.accountId(), List.of()).stream()
			.map(StandingPosition::departmentId)
			.filter(Objects::nonNull)
			.distinct()
			.forEach(departmentId -> {
				Set<Permission> granted = access.permissionsAt(viewer.clubId(), viewer.accountId(),
					AccessScope.department(departmentId));
				if (granted.contains(Permission.MEM_04)) {
					contacts.add(departmentId);
				}
				if (granted.contains(Permission.MEM_01)) {
					students.add(departmentId);
				}
			});
		return new MemberContext(viewer, profiles.profilesOf(Set.copyOf(accountIds)),
			departments.findAll(viewer.clubId()).stream()
				.collect(Collectors.toMap(ClubDepartment::id, Function.identity())),
			open, Set.copyOf(contacts), Set.copyOf(students));
	}

}
