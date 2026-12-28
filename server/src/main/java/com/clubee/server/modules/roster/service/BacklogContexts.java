package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.asset.api.MemberLoan;
import com.clubee.server.modules.asset.api.MemberLoans;
import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import com.clubee.server.modules.task.api.MemberTaskDetail;
import com.clubee.server.modules.task.api.MemberTasks;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class BacklogContexts {

	private final BacklogItemRepository items;

	private final MemberTasks tasks;

	private final StandingPositions positions;

	private final MemberLoans loans;

	private final MemberEventDuties duties;

	private final RosterPeople people;

	BacklogContext load(UUID clubId, Collection<BacklogItem> items) {
		Map<UUID, MemberTaskDetail> taskById = tasks.describe(clubId, refs(items, BacklogContext::isTask));
		Map<UUID, PositionInfo> positionById = positions.describe(clubId,
			refs(items, item -> item.getKind() == BacklogKind.POSITION));
		Map<UUID, MemberLoan> loanById = loans.find(clubId,
			refs(items, item -> item.getKind() == BacklogKind.ASSET_LOAN));
		Map<UUID, EventDutyScope> scopeById = duties.describe(Stream.concat(
			taskById.values().stream().map(MemberTaskDetail::scopeId),
			positionById.values().stream().filter(position -> !position.standing()).map(PositionInfo::scopeId))
			.filter(Objects::nonNull)
			.collect(Collectors.toSet()));
		Set<UUID> named = new HashSet<>();
		items.forEach(item -> {
			named.add(item.getFormerMemberId());
			named.add(item.getResolutionPersonId());
			named.add(item.getResolvedBy());
		});
		taskById.values().forEach(task -> {
			named.add(task.ownerId());
			named.add(task.assignerId());
		});
		scopeById.values().forEach(scope -> named.add(scope.leadAccountId()));
		return new BacklogContext(taskById, positionById, loanById, scopeById, people.of(named));
	}

	String nameOf(UUID accountId) {
		return people.of(accountId).fullName();
	}

	int countOpen(UUID clubId, UUID membershipId) {
		List<BacklogItem> left = items.findByMembershipId(membershipId);
		if (left.isEmpty()) {
			return 0;
		}
		BacklogContext context = load(clubId, left);
		return (int) left.stream().filter(context::isOpen).count();
	}

	private static Set<UUID> refs(Collection<BacklogItem> items, Predicate<BacklogItem> matches) {
		return items.stream().filter(matches).map(BacklogItem::getRefId).collect(Collectors.toSet());
	}

}
