package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.member.api.DepartmentStintEntry;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipStatusEntry;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.dto.DepartmentRefResponse;
import com.clubee.server.modules.roster.dto.DepartmentStintResponse;
import com.clubee.server.modules.roster.dto.MemberDetailResponse;
import com.clubee.server.modules.roster.dto.MemberDetailResponse.BoardView;
import com.clubee.server.modules.roster.dto.MemberInfoChangeResponse;
import com.clubee.server.modules.roster.dto.MemberStatusChangeResponse;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberDetailService {

	private final RosterGate gate;

	private final MembershipRecords records;

	private final MemberContexts contexts;

	private final MemberActions actions;

	private final BacklogItemRepository backlog;

	@Transactional(readOnly = true)
	public MemberDetailResponse find(String clubId, UUID accountId, String membershipId) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		return detail(viewer, gate.requireMember(viewer, membershipId));
	}

	MemberDetailResponse detail(RosterViewer viewer, MembershipRecord member) {
		boolean board = viewer.has(Permission.MEM_11);
		MemberContext context = contexts.load(viewer, Set.of(member.accountId()));
		return MemberDetailResponse.of(context.summary(member),
			board ? boardView(context, member) : BoardView.HIDDEN, actions.ofMember(viewer, member));
	}

	private BoardView boardView(MemberContext context, MembershipRecord member) {
		return new BoardView(member.leftOn(), member.exitKind(), member.leaveReason(), member.internalNote(),
			records.infoHistory(member.id()).stream()
				.map(entry -> new MemberInfoChangeResponse(entry.at(),
					new PersonRefResponse(entry.actor().id(), entry.actor().fullName()), entry.field().key(),
					entry.from(), entry.to()))
				.toList(),
			records.statusHistory(member.id()).stream().map(MemberDetailService::toChange).toList(),
			records.findByPerson(member.clubId(), member.accountId()).stream()
				.filter(past -> past.status() == MemberStatus.LEFT && !past.id().equals(member.id()))
				.map(context::past)
				.toList(),
			records.departmentHistory(member.id()).stream()
				.filter(stint -> !stint.cancelledSameDay())
				.map(stint -> toStint(context, stint))
				.toList(),
			(int) backlog.findByMembershipId(member.id()).stream().filter(item -> !item.isResolved()).count());
	}

	private static MemberStatusChangeResponse toChange(MembershipStatusEntry entry) {
		return new MemberStatusChangeResponse(entry.at(),
			new PersonRefResponse(entry.actor().id(), entry.actor().fullName()), entry.from(), entry.to(),
			entry.reason());
	}

	private static DepartmentStintResponse toStint(MemberContext context, DepartmentStintEntry stint) {
		DepartmentRefResponse current = context.department(stint.department().id());
		return new DepartmentStintResponse(current != null ? current
			: new DepartmentRefResponse(stint.department().id(), stint.department().name()), stint.fromOn(),
			stint.toOn(), stint.changedBy() == null ? null
				: new PersonRefResponse(stint.changedBy().id(), stint.changedBy().fullName()));
	}

}
