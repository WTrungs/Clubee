package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.attendance.api.SessionAttentionQuery;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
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
class SessionAttentionService implements SessionAttentionQuery {

	private final AbsenceRequestRepository absences;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, Integer> countFor(UUID accountId, Collection<ClubStanding> runningClubs) {
		Set<UUID> managed = ClubStanding.clubsHolding(runningClubs, Permission.ATT_03);
		Set<UUID> departments = runningClubs.stream()
			.flatMap(club -> club.departmentsWith(Permission.ATT_03).stream())
			.collect(Collectors.toSet());
		Set<UUID> working = ClubStanding.clubsWhere(runningClubs, ClubStanding::working);
		return managed.isEmpty() && departments.isEmpty() && working.isEmpty() ? Map.of()
			: ClubCount.byClub(absences.countReviewableByClub(managed, departments, working, accountId));
	}

}
