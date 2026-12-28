package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.asset.api.LoanAttentionQuery;
import com.clubee.server.modules.attendance.api.SessionAttentionQuery;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.event.api.EventAttention;
import com.clubee.server.modules.event.api.EventAttentionQuery;
import com.clubee.server.modules.finance.api.FinanceAttention;
import com.clubee.server.modules.finance.api.FinanceAttentionQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.recruitment.api.ApplicationAttentionQuery;
import com.clubee.server.modules.roster.api.RosterAttention;
import com.clubee.server.modules.roster.api.RosterAttentionQuery;
import com.clubee.server.modules.statistics.dto.NavCountsResponse;
import com.clubee.server.modules.statistics.dto.NavCountsResponse.ClubTotal;
import com.clubee.server.modules.task.api.TaskAttention;
import com.clubee.server.modules.task.api.TaskAttentionQuery;
import com.clubee.server.modules.term.api.HandoverAttentionQuery;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NavCountService {

	private final ClubAccess clubAccess;

	private final ClubQuery clubQuery;

	private final RosterAttentionQuery roster;

	private final EventAttentionQuery events;

	private final SessionAttentionQuery sessions;

	private final TaskAttentionQuery tasks;

	private final LoanAttentionQuery loans;

	private final FinanceAttentionQuery finance;

	private final ApplicationAttentionQuery applications;

	private final HandoverAttentionQuery handovers;

	@Transactional(readOnly = true)
	public NavCountsResponse countsOf(UUID accountId, String clubId) {
		List<ClubStanding> standings = clubAccess.standingsOf(accountId);
		Set<UUID> memberClubs = ClubStanding.clubsWhere(standings, standing -> true);
		Map<UUID, TaskAttention> taskCounts = tasks.countFor(accountId, memberClubs);
		Set<UUID> involvedClubs = new HashSet<>(memberClubs);
		involvedClubs.addAll(taskCounts.keySet());
		Set<UUID> dissolved = clubQuery.dissolvedAmong(involvedClubs);
		Map<UUID, ClubNavCounts> byClub = countByClub(accountId, standings.stream()
			.filter(standing -> !dissolved.contains(standing.clubId()))
			.toList(), taskCounts);
		int myTasks = taskCounts.entrySet().stream()
			.filter(entry -> !dissolved.contains(entry.getKey()))
			.mapToInt(entry -> entry.getValue().toStart())
			.sum();
		ClubNavCounts selected = QueryParams.uuid(clubId).map(byClub::get).orElse(ClubNavCounts.NONE);
		return new NavCountsResponse(selected.items(myTasks), byClub.entrySet().stream()
			.map(entry -> new ClubTotal(entry.getKey(), entry.getValue().total()))
			.filter(club -> club.total() > 0)
			.toList(), selected.detail());
	}

	private Map<UUID, ClubNavCounts> countByClub(UUID accountId, List<ClubStanding> running,
		Map<UUID, TaskAttention> taskCounts) {
		if (running.isEmpty()) {
			return Map.of();
		}
		Map<UUID, RosterAttention> rosterCounts = roster.countFor(accountId, running);
		Map<UUID, EventAttention> eventCounts = events.countFor(running);
		Map<UUID, Integer> sessionCounts = sessions.countFor(accountId, running);
		Map<UUID, Integer> loanCounts = loans.countFor(running);
		Map<UUID, FinanceAttention> financeCounts = finance.countFor(accountId, running);
		Map<UUID, Integer> applicationCounts = applications.countFor(running);
		Map<UUID, Integer> handoverCounts = handovers.countFor(accountId,
			ClubStanding.clubsWhere(running, standing -> standing.status() == MemberStatus.ACTIVE));
		Map<UUID, ClubNavCounts> byClub = new LinkedHashMap<>();
		for (ClubStanding standing : running) {
			UUID id = standing.clubId();
			byClub.put(id, new ClubNavCounts(rosterCounts.getOrDefault(id, RosterAttention.NONE),
				eventCounts.getOrDefault(id, EventAttention.NONE), sessionCounts.getOrDefault(id, 0),
				taskCounts.getOrDefault(id, TaskAttention.NONE).total(), loanCounts.getOrDefault(id, 0),
				financeCounts.getOrDefault(id, FinanceAttention.NONE), applicationCounts.getOrDefault(id, 0),
				handoverCounts.getOrDefault(id, 0)));
		}
		return byClub;
	}

}
