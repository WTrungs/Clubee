package com.clubee.server.modules.event.service;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.event.api.EventAttention;
import com.clubee.server.modules.event.api.EventAttentionQuery;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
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
class EventAttentionService implements EventAttentionQuery {

	private final EventRepository events;

	private final EventCoHostRepository coHosts;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, EventAttention> countFor(Collection<ClubStanding> runningClubs) {
		Set<UUID> approves = ClubStanding.clubsHolding(runningClubs, Permission.EVT_05);
		Map<UUID, Integer> approvals = approves.isEmpty() ? Map.of()
			: ClubCount.byClub(events.countByClubAndStatus(approves, EventStatus.PENDING_APPROVAL));
		Set<UUID> answers = ClubStanding.clubsHolding(runningClubs, Permission.EVT_13);
		Map<UUID, Integer> invites = answers.isEmpty() ? Map.of()
			: ClubCount.byClub(coHosts.countUnansweredByClub(answers, EventStatus.STAFF_ACTIVE));
		return runningClubs.stream().map(ClubStanding::clubId)
			.collect(Collectors.toMap(clubId -> clubId, clubId -> new EventAttention(approvals.getOrDefault(clubId, 0),
				invites.getOrDefault(clubId, 0))));
	}

}
