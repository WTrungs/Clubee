package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import com.clubee.server.modules.notification.api.AudienceGroup;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DepartmentAudienceSource implements AnnouncementAudienceSource {

	private final ClubAccess clubAccess;

	private final DepartmentQuery departments;

	private final MembershipQuery memberships;

	@Override
	public AnnouncementAudienceKind kind() {
		return AnnouncementAudienceKind.DEPARTMENT;
	}

	@Override
	public List<AudienceGroup> groupsFor(UUID clubId, UUID accountId) {
		List<DepartmentView> allowed = clubAccess.standingOf(clubId, accountId)
			.map(standing -> departmentsOf(clubId, standing))
			.orElse(List.of());
		if (allowed.isEmpty()) {
			return List.of();
		}
		Map<UUID, List<UUID>> rosterByDepartment = memberships.findRosterByClub(clubId).stream()
			.filter(member -> member.mainDepartmentId() != null)
			.collect(Collectors.groupingBy(MembershipView::mainDepartmentId,
				Collectors.mapping(MembershipView::accountId, Collectors.toList())));
		return allowed.stream()
			.map(department -> new AudienceGroup(kind(), department.id(), "Ban " + department.name(),
				rosterByDepartment.getOrDefault(department.id(), List.of())))
			.toList();
	}

	@Override
	public boolean contains(UUID clubId, UUID scopeId, UUID accountId) {
		return memberships.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.filter(member -> scopeId.equals(member.mainDepartmentId()))
			.isPresent();
	}

	private List<DepartmentView> departmentsOf(UUID clubId, ClubStanding standing) {
		return departments.findActive(clubId).stream()
			.filter(department -> standing.has(Permission.NOT_01, department.id()))
			.toList();
	}

}
