package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingAppointments;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.task.api.MemberTaskPart;
import com.clubee.server.modules.task.api.MemberTasks;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class BacklogCandidates {

	private final MemberTasks tasks;

	private final StandingAppointments appointments;

	private final MemberEventDuties duties;

	private final MembershipQuery memberships;

	Set<UUID> of(BacklogItem item, BacklogContext context) {
		Set<UUID> candidates = new HashSet<>(switch (item.getKind()) {
			case TASK -> tasks.candidatesFor(item.getClubId(), item.getRefId(), MemberTaskPart.OWNER);
			case TASK_REVIEW -> tasks.candidatesFor(item.getClubId(), item.getRefId(), MemberTaskPart.ASSIGNER);
			case POSITION -> forPosition(item.getClubId(), context.position(item));
			case ASSET_LOAN -> Set.<UUID>of();
		});
		candidates.remove(item.getFormerMemberId());
		return candidates;
	}

	boolean includes(BacklogItem item, BacklogContext context, UUID accountId) {
		if (item.getKind() != BacklogKind.TASK_REVIEW) {
			return of(item, context).contains(accountId);
		}
		return !accountId.equals(item.getFormerMemberId())
			&& tasks.accepts(item.getClubId(), item.getRefId(), MemberTaskPart.ASSIGNER, accountId);
	}

	boolean leadsAnotherSubcommittee(PositionInfo position, UUID accountId) {
		return position.role() == PositionRole.SUBCOMMITTEE_LEAD
			&& duties.leadsOfSiblingSubcommittees(position.scopeId()).contains(accountId);
	}

	private Set<UUID> forPosition(UUID clubId, PositionInfo position) {
		if (position == null) {
			return Set.of();
		}
		if (position.standing()) {
			return appointments.candidatesFor(clubId, position.id());
		}
		Set<UUID> working = memberships.findWorkingByClub(clubId).stream()
			.map(MembershipView::accountId)
			.collect(Collectors.toSet());
		if (position.role() == PositionRole.SUBCOMMITTEE_LEAD) {
			working.removeAll(duties.leadsOfSiblingSubcommittees(position.scopeId()));
		}
		return working;
	}

}
