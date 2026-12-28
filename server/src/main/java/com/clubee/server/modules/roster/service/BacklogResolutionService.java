package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.StandingAppointments;
import com.clubee.server.modules.roster.dto.BacklogItemResponse;
import com.clubee.server.modules.roster.dto.ResolveBacklogRequest;
import com.clubee.server.modules.roster.entity.BacklogAction;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import com.clubee.server.modules.task.api.MemberTaskHandover;
import com.clubee.server.modules.task.api.MemberTaskPart;
import com.clubee.server.modules.task.api.MemberTasks;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BacklogResolutionService {

	private final RosterGate gate;

	private final BacklogQueryService queries;

	private final BacklogItemRepository items;

	private final BacklogContexts contexts;

	private final BacklogViews views;

	private final BacklogCandidates candidates;

	private final MemberTasks tasks;

	private final StandingAppointments appointments;

	private final MemberEventDuties duties;

	private final MemberNotices notices;

	private final Clock clock;

	@Transactional
	public BacklogItemResponse resolve(String clubId, UUID actorId, String itemId, ResolveBacklogRequest request) {
		RosterViewer viewer = gate.enterForWrite(clubId, actorId);
		BacklogQueryService.requireBoard(viewer);
		BacklogItem item = queries.require(viewer, itemId);
		RosterGate.requireVersion(request.version(), item.getVersion(), "error.backlog.versionConflict");
		BacklogContext context = contexts.load(viewer.clubId(), List.of(item));
		requireOpen(item, context);
		switch (requireAllowed(viewer, item, context, request.action())) {
			case DISMISS -> item.resolve(BacklogAction.DISMISS, null,
				Reasons.require(request.reason(), "reason", "error.member.validation.reason"), actorId,
				Instant.now(clock));
			case REASSIGN -> reassign(viewer, item, context, request.userId());
			case APPOINT -> appoint(viewer, item, context, request.userId());
		}
		BacklogItem resolved = items.saveAndFlush(item);
		return views.toResponses(viewer, List.of(resolved), contexts.load(viewer.clubId(), List.of(resolved)))
			.getFirst();
	}

	private static void requireOpen(BacklogItem item, BacklogContext context) {
		if (context.isOpen(item)) {
			return;
		}
		BusinessException resolved = new BusinessException(ErrorCode.BACKLOG_RESOLVED);
		throw item.isResolved() ? resolved
			: resolved.withDetail("error.backlog.settled", context.settledNote(item));
	}

	private BacklogAction requireAllowed(RosterViewer viewer, BacklogItem item, BacklogContext context, String value) {
		ErrorCode block = views.blocksOf(viewer, List.of(item), context).get(item.getRefId());
		if (block != null && BacklogAction.APPOINT.name().equals(value)) {
			throw new BusinessException(block).withDetail("error.backlog.blocked", BacklogViews.reasonOf(block));
		}
		return BacklogViews.actionsOf(item, context, block).stream()
			.filter(action -> action.name().equals(value))
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withDetail("error.backlog.action")
				.withFieldError("action", "validation.backlog.action"));
	}

	private void reassign(RosterViewer viewer, BacklogItem item, BacklogContext context, String userId) {
		boolean owner = item.getKind() == BacklogKind.TASK;
		UUID chosen = choose(item, context, userId, owner ? "validation.backlog.owner" : "validation.backlog.assigner");
		String former = context.person(item.getFormerMemberId()).fullName();
		String title = context.title(item);
		tasks.handOver(item.getClubId(), item.getRefId(),
			new MemberTaskHandover(owner ? MemberTaskPart.OWNER : MemberTaskPart.ASSIGNER, chosen, viewer.accountId(),
				"Giao lại cho " + contexts.nameOf(chosen) + " (thay " + former + " đã rời CLB).",
				owner ? "Bạn được giao lại việc " + title : "Bạn nghiệm thu việc " + title + " thay " + former));
		item.resolve(BacklogAction.REASSIGN, chosen, null, viewer.accountId(), Instant.now(clock));
	}

	private void appoint(RosterViewer viewer, BacklogItem item, BacklogContext context, String userId) {
		PositionInfo position = context.position(item);
		QueryParams.uuid(userId)
			.filter(id -> candidates.leadsAnotherSubcommittee(position, id))
			.ifPresent(id -> {
				throw new BusinessException(ErrorCode.LEAD_TAKEN).withFieldError("userId", "validation.backlog.leadTaken");
			});
		UUID chosen = choose(item, context, userId,
			position.standing() ? "validation.backlog.standing" : "validation.backlog.event");
		String reason = "Thay " + context.person(item.getFormerMemberId()).fullName() + " đã rời CLB.";
		if (position.standing()) {
			appointments.appoint(item.getClubId(), position.id(), chosen, viewer.accountId(), reason);
			notices.appointed(viewer.club(), chosen, context.title(item), viewer.accountId());
		}
		else {
			duties.replaceLead(item.getClubId(), position.scopeId(), chosen, viewer.accountId(), reason);
		}
		item.resolve(BacklogAction.APPOINT, chosen, null, viewer.accountId(), Instant.now(clock));
	}

	private UUID choose(BacklogItem item, BacklogContext context, String userId, String fieldKey) {
		return QueryParams.uuid(userId)
			.filter(id -> candidates.includes(item, context, id))
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withDetail("error.backlog.person")
				.withFieldError("userId", fieldKey));
	}

}
