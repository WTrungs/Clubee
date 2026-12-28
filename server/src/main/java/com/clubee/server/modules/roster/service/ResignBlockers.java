package com.clubee.server.modules.roster.service;

import com.clubee.server.common.text.MoneyText;
import com.clubee.server.modules.asset.api.MemberLoans;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.finance.api.MemberAdvances;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.EventPosition;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.roster.dto.ResignBlockerResponse;
import com.clubee.server.modules.roster.dto.ResignBlockerResponse.Kind;
import com.clubee.server.modules.task.api.MemberTask;
import com.clubee.server.modules.task.api.MemberTasks;
import com.clubee.server.modules.term.api.HandoverAppointees;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ResignBlockers {

	private static final String APPOINTMENT_TITLE = "Kết quả bầu của nhiệm kỳ mới";

	private final StandingPositions positions;

	private final MemberEventDuties duties;

	private final MemberTasks tasks;

	private final MemberAdvances advances;

	private final MemberLoans loans;

	private final HandoverAppointees appointees;

	private final ClubQuery clubs;

	List<ResignBlockerResponse> of(MembershipRecord member) {
		UUID clubId = member.clubId();
		UUID accountId = member.accountId();
		List<ResignBlockerResponse> blockers = new ArrayList<>();
		positions.findOpen(clubId).stream()
			.filter(position -> position.accountId().equals(accountId))
			.map(position -> new ResignBlockerResponse(Kind.POSITION, position.id(), clubId, position.title()))
			.forEach(blockers::add);
		List<EventPosition> own = positions.openEventPositionsOf(clubId, accountId);
		Map<UUID, EventDutyScope> scopes = duties.describe(own.stream().map(EventPosition::scopeId).toList());
		Map<UUID, PositionInfo> named = positions.describe(List.of(clubId),
			own.stream().map(EventPosition::id).toList());
		own.stream()
			.map(position -> new ResignBlockerResponse(Kind.POSITION, position.id(), clubId,
				titleOf(position, scopes.get(position.scopeId()), named.get(position.id()))))
			.forEach(blockers::add);
		blockers.addAll(taskBlockers(tasks.activeInClub(clubId, accountId), accountId));
		blockers.addAll(coHostBlockers(clubId, accountId));
		advances.openOf(clubId, accountId).stream()
			.map(advance -> new ResignBlockerResponse(Kind.ADVANCE, advance.id(), clubId,
				advance.purpose() + " (" + MoneyText.format(advance.amount()) + ")"))
			.forEach(blockers::add);
		loans.onLoanOf(clubId, accountId).stream()
			.map(loan -> new ResignBlockerResponse(Kind.ASSET_LOAN, loan.id(), clubId, loan.title()))
			.forEach(blockers::add);
		appointees.findOpen(clubId)
			.filter(handover -> handover.appointeeIds().contains(accountId))
			.map(handover -> new ResignBlockerResponse(Kind.APPOINTMENT, handover.id(), clubId, APPOINTMENT_TITLE))
			.ifPresent(blockers::add);
		return List.copyOf(blockers);
	}

	private List<ResignBlockerResponse> coHostBlockers(UUID homeClubId, UUID accountId) {
		Set<UUID> subcommittees = duties.activeCoHostSubcommitteesOf(homeClubId, accountId);
		if (subcommittees.isEmpty()) {
			return List.of();
		}
		Map<UUID, EventDutyScope> scopes = duties.describe(subcommittees);
		Set<UUID> hosts = duties.hostClubsOf(homeClubId, accountId);
		Map<UUID, String> hostNames = clubs.namesOf(hosts);
		Stream<ResignBlockerResponse> leads = hosts.stream().sorted()
			.flatMap(host -> positions.openEventPositionsOf(host, accountId).stream())
			.filter(position -> subcommittees.contains(position.scopeId()))
			.map(position -> new ResignBlockerResponse(Kind.POSITION, position.id(), position.clubId(),
				sharedTitleOf(position, scopes.get(position.scopeId()), hostNames.get(position.clubId()))));
		return Stream.concat(leads,
			taskBlockers(tasks.activeInSubcommittees(subcommittees, accountId), accountId).stream()).toList();
	}

	private static List<ResignBlockerResponse> taskBlockers(List<MemberTask> active, UUID accountId) {
		return Stream.concat(
			active.stream()
				.filter(task -> task.ownerId().equals(accountId))
				.map(task -> new ResignBlockerResponse(Kind.TASK, task.id(), task.clubId(), task.title())),
			active.stream()
				.filter(task -> task.assignerId().equals(accountId) && !task.ownerId().equals(accountId))
				.map(task -> new ResignBlockerResponse(Kind.TASK_REVIEW, task.id(), task.clubId(), task.title())))
			.toList();
	}

	private static String titleOf(EventPosition position, EventDutyScope scope, PositionInfo info) {
		if (scope != null && MemberDepartures.LEAD_ROLES.contains(position.role())) {
			return scope.title();
		}
		return info == null ? position.role().title() : info.title();
	}

	private static String sharedTitleOf(EventPosition position, EventDutyScope scope, String hostName) {
		return scope == null ? position.role().title()
			: "Trưởng tiểu ban " + scope.subcommitteeName() + " (" + scope.eventName() + ", " + hostName + ")";
	}

}
