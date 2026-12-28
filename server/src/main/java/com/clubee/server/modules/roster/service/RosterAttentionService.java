package com.clubee.server.modules.roster.service;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.api.RosterAttention;
import com.clubee.server.modules.roster.api.RosterAttentionQuery;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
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
class RosterAttentionService implements RosterAttentionQuery {

	private final MembershipRecords records;

	private final LeaveRequestRepository leaveRequests;

	private final BacklogContexts backlogs;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, RosterAttention> countFor(UUID accountId, Collection<ClubStanding> runningClubs) {
		Map<UUID, Integer> joins = records
			.countPendingByClub(ClubStanding.clubsHolding(runningClubs, Permission.MEM_03));
		Set<UUID> decidesLeave = ClubStanding.clubsHolding(runningClubs, Permission.MEM_05);
		Map<UUID, Integer> leaves = decidesLeave.isEmpty() ? Map.of()
			: ClubCount.byClub(leaveRequests.countPendingFromOthers(decidesLeave, accountId));
		Map<UUID, Integer> backlog = backlogs
			.countOpenByClub(ClubStanding.clubsHolding(runningClubs, Permission.MEM_09));
		return runningClubs.stream().map(ClubStanding::clubId)
			.collect(Collectors.toMap(clubId -> clubId, clubId -> new RosterAttention(joins.getOrDefault(clubId, 0),
				leaves.getOrDefault(clubId, 0), backlog.getOrDefault(clubId, 0))));
	}

}
