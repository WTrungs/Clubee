package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.task.dto.TaskPersonRef;
import com.clubee.server.modules.task.dto.TaskScopeRef;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TaskGuard {

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	private final ClubSettingsQuery clubSettingsQuery;

	private final EventTaskScopeProvider eventScopeProvider;

	private final ObjectProvider<ClubMembershipSummaryProvider> clubSummaryProvider;

	ClubActivitySettings activitySettingsOf(UUID clubId) {
		return clubSettingsQuery.activitySettingsOf(clubId);
	}

	MembershipView requireRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	boolean isRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(MembershipView::canAccessClub)
			.orElse(false);
	}

	boolean isActiveMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(v -> v.status() == MemberStatus.ACTIVE || v.status() == MemberStatus.PROBATION)
			.orElse(false);
	}

	List<UUID> workingMemberIds(UUID clubId) {
		return membershipQuery.findWorkingByClub(clubId).stream()
			.map(MembershipView::accountId)
			.distinct()
			.toList();
	}

	boolean canAssignClubWide(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && clubAccess.accessOf(clubId, accountId).can(PermissionKey.ASSIGN_TASK);
	}

	boolean isBoardMember(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && clubAccess.accessOf(clubId, accountId).canCode("TASK-06");
	}

	boolean canAssignInScope(UUID clubId, TaskScopeType scopeType, UUID scopeId, UUID accountId) {
		boolean clubWide = canAssignClubWide(clubId, accountId);
		if (scopeType == TaskScopeType.CLUB) {
			return clubWide;
		}
		return eventScopeProvider.canManageEventScope(clubId, scopeType.name(), scopeId, accountId, clubWide);
	}

	Optional<EventScopeInfo> eventScopeOf(UUID clubId, TaskScopeType scopeType, UUID scopeId) {
		if (scopeType == TaskScopeType.CLUB) {
			return Optional.empty();
		}
		return eventScopeProvider.findScope(clubId, scopeType.name(), scopeId);
	}

	String lockReasonOf(Task task) {
		if (task.getScopeType() == TaskScopeType.CLUB) {
			return null;
		}
		return eventScopeOf(task.getClubId(), task.getScopeType(), task.getScopeId())
			.map(EventScopeInfo::readOnlyReason)
			.orElse(null);
	}

	boolean isEventParticipantForTask(Task task, UUID accountId) {
		if (task.getScopeType() == TaskScopeType.CLUB) {
			return false;
		}
		return eventScopeOf(task.getClubId(), task.getScopeType(), task.getScopeId())
			.map(info -> eventScopeProvider.isEventParticipant(info.eventId(), accountId))
			.orElse(false);
	}

	boolean canAccessTaskClub(Task task, UUID accountId) {
		return isRosterMember(task.getClubId(), accountId) || isEventParticipantForTask(task, accountId);
	}

	boolean canViewTask(Task task, UUID viewerId, Set<UUID> collaboratorIds) {
		if (task.getOwnerId().equals(viewerId)
				|| task.getAssignerId().equals(viewerId)
				|| collaboratorIds.contains(viewerId)) {
			return true;
		}
		if (isBoardMember(task.getClubId(), viewerId) || canAssignClubWide(task.getClubId(), viewerId)) {
			return true;
		}
		if (task.getScopeType() != TaskScopeType.CLUB) {
			return eventScopeOf(task.getClubId(), task.getScopeType(), task.getScopeId())
				.map(info -> eventScopeProvider.canManageEventScope(
					task.getClubId(), task.getScopeType().name(), task.getScopeId(), viewerId, false)
					|| eventScopeProvider.isEventParticipant(info.eventId(), viewerId))
				.orElse(false);
		}
		return false;
	}

	TaskScopeRef resolveScopeRef(Task task) {
		if (task.getScopeType() == TaskScopeType.CLUB) {
			return new TaskScopeRef("CLUB", null, "Toàn CLB", null, null);
		}
		return eventScopeOf(task.getClubId(), task.getScopeType(), task.getScopeId())
			.map(info -> new TaskScopeRef(
				info.scopeType(), info.scopeId(), info.scopeName(), info.eventId(), info.eventName()))
			.orElseGet(() -> new TaskScopeRef(task.getScopeType().name(), task.getScopeId(), "", null, null));
	}

	Map<UUID, TaskPersonRef> personRefsOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		return accountDirectory.namesOf(accountIds).entrySet().stream()
			.collect(Collectors.toMap(
				Map.Entry::getKey,
				e -> new TaskPersonRef(e.getKey(), e.getValue().fullName())));
	}

	String resolveClubName(UUID clubId, UUID accountId) {
		ClubMembershipSummaryProvider provider = clubSummaryProvider.getIfAvailable();
		if (provider == null) {
			return "CLB";
		}
		return provider.membershipsOf(accountId).stream()
			.filter(s -> s.clubId().equals(clubId))
			.map(ClubMembershipSummary::clubName)
			.findFirst()
			.orElse("CLB");
	}

	static void requireVersion(Long requested, long current) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.task.version");
		}
	}

}
