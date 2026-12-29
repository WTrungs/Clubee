package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.club.api.ClubSummaryRef;
import com.clubee.server.modules.event.dto.CoHostClubRef;
import com.clubee.server.modules.event.dto.CoHostDecisionRequest;
import com.clubee.server.modules.event.dto.CoHostResponse;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.InviteCoHostRequest;
import com.clubee.server.modules.event.dto.RemoveCoHostRequest;
import com.clubee.server.modules.event.dto.SharedEventResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventCoHostService {

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private static final int MESSAGE_MAX = 500;

	private static final Set<EventCoHostStatus> ACTIVE_STATUSES = Set.of(
		EventCoHostStatus.SENT, EventCoHostStatus.ACCEPTED);

	private final EventRepository eventRepository;

	private final EventCoHostRepository coHostRepository;

	private final EventStaffRepository staffRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final ClubDirectoryQuery clubDirectoryQuery;

	private final EventGuard guard;

	private final EventNotices notices;

	private final Clock clock;
	private final com.clubee.server.common.security.ClubMutationLock locks;
	private final com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;
	private final com.clubee.server.modules.audit.api.AuditTrail audit;

	@Transactional(readOnly = true)
	public List<CoHostResponse> listCoHosts(UUID clubId, UUID eventId, UUID viewerId) {
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.EVENT_NOT_FOUND);
			});
		boolean rosterOrStaff = guard.isRosterMember(clubId, viewerId) || guard.isEventStaff(event, viewerId);
		boolean coHostBoardOnly = !rosterOrStaff && isCoHostBoardViewer(event, viewerId);
		if (!rosterOrStaff && !coHostBoardOnly) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		if (!coHostBoardOnly && !guard.isOrganizer(event, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		List<EventCoHost> list = coHostRepository.findByEventIdOrderByInvitedAtDescIdDesc(eventId);
		Instant now = Instant.now(clock);
		Map<UUID, Integer> staffCounts = staffCountsByClub(eventId);
		Map<UUID, EventPersonRef> people = peopleOf(list);
		boolean canManage = !coHostBoardOnly && event.effectiveStatus(now).isStaffActive()
			&& guard.can(event, viewerId, "EVT-12");
		return list.stream()
			.map(ch -> toCoHostResponse(ch, staffCounts, people, canManage))
			.toList();
	}

	@Transactional
	public CoHostResponse invite(UUID clubId, UUID eventId, UUID actorId, InviteCoHostRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-12")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}

		UUID targetClubId = request == null ? null : request.clubId();
		String message = request == null ? "" : request.message();
		Map<String, String> errors = new LinkedHashMap<>();
		ClubSummaryRef targetClub = null;
		if (targetClubId == null || targetClubId.equals(clubId)) {
			errors.put("clubId", "Chọn CLB khác để mời đồng tổ chức.");
		}
		else {
			targetClub = clubDirectoryQuery.findActiveClub(targetClubId).orElse(null);
			if (targetClub == null) {
				errors.put("clubId", "CLB được mời không tồn tại hoặc không hoạt động.");
			}
		}
		if (message.length() > MESSAGE_MAX) {
			errors.put("message", "Lời mời tối đa 500 ký tự.");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.event.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}
		if (coHostRepository.existsByEventIdAndCoHostClubIdAndStatusIn(eventId, targetClubId, ACTIVE_STATUSES)) {
			throw new BusinessException(ErrorCode.CO_HOST_EXISTS);
		}

		EventCoHost saved = coHostRepository.saveAndFlush(EventCoHost.invite(
			eventId, clubId, targetClub.id(), targetClub.name(), message, actorId, now));
		audit.record(new com.clubee.server.modules.audit.api.AuditRecord(clubId, actorId, "INVITE_CO_HOST", com.clubee.server.modules.audit.api.AuditObjectType.CLUB, saved.getId().toString(), saved.getCoHostClubName(), null, Map.of("status", saved.getStatus().name()), null));
		notices.coHostInvited(event, saved, actorId);
		return toCoHostResponse(saved, staffCountsByClub(eventId), peopleOf(List.of(saved)), true);
	}

	@Transactional
	public CoHostResponse remove(
			UUID clubId, UUID eventId, UUID coHostId, UUID actorId, RemoveCoHostRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.can(event, actorId, "EVT-12")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		EventCoHost coHost = coHostRepository.findByIdAndEventIdAndHostClubId(coHostId, eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CO_HOST_NOT_FOUND));
		requireCoHostVersion(request == null ? null : request.version(), coHost.getVersion());

		Instant now = Instant.now(clock);
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (coHost.getStatus() != EventCoHostStatus.ACCEPTED) {
			throw new BusinessException(ErrorCode.CO_HOST_NOT_ACTIVE);
		}
		String reason = request == null ? "" : request.reason();
		if (reason.length() < REASON_MIN || reason.length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("reason", "Nhập lý do gỡ từ 5 đến 500 ký tự.");
		}

		List<EventStaff> removedStaff = staffRepository
			.findByEventIdAndSourceClubIdAndLeftAtIsNull(eventId, coHost.getCoHostClubId());
		Set<UUID> removedAccountIds = new HashSet<>();
		for (EventStaff s : removedStaff) {
			removedAccountIds.add(s.getAccountId());
		}
		if (!removedAccountIds.isEmpty()) {
			for (EventSubcommittee sub : subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId)) {
				if (sub.getLeadAccountId() != null && removedAccountIds.contains(sub.getLeadAccountId())) {
					audit.record(new com.clubee.server.modules.audit.api.AuditRecord(clubId, actorId, "REVOKE_SUBCOMMITTEE_LEAD", com.clubee.server.modules.audit.api.AuditObjectType.POSITION, sub.getId().toString(), sub.getName(), Map.of("leadAccountId", sub.getLeadAccountId().toString()), null, reason));
					positionRecorder.finishScope(clubId, actorId, sub.getId(), reason);
					sub.clearLead();
					subcommitteeRepository.save(sub);
				}
			}
		}
		for (EventStaff s : removedStaff) {
			s.leave(now);
			staffRepository.save(s);
		}
		for (UUID accountId : removedAccountIds) {
			positionRecorder.finishIneligibleForPerson(clubId, actorId, eventId, accountId, reason);
		}
		coHost.remove(actorId, reason, now);
		coHost = coHostRepository.saveAndFlush(coHost);
		audit.record(new com.clubee.server.modules.audit.api.AuditRecord(clubId, actorId, "REMOVE_CO_HOST", com.clubee.server.modules.audit.api.AuditObjectType.CLUB, coHost.getId().toString(), coHost.getCoHostClubName(), Map.of("status", "ACCEPTED"), Map.of("status", "REMOVED"), reason));

		notices.coHostRemoved(event, coHost, removedAccountIds, actorId);
		return toCoHostResponse(coHost, staffCountsByClub(eventId), peopleOf(List.of(coHost)), false);
	}

	@Transactional(readOnly = true)
	public List<SharedEventResponse> listInvitations(UUID clubId, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		if (!guard.canScope(clubId, viewerId, "EVT-13", "CLUB", clubId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.cohost.forbidden.view");
		}
		List<EventCoHost> invitations = coHostRepository.findByCoHostClubIdOrderByInvitedAtDescIdDesc(clubId);
		if (invitations.isEmpty()) {
			return List.of();
		}
		List<UUID> eventIds = invitations.stream().map(EventCoHost::getEventId).distinct().toList();
		Map<UUID, Event> eventById = new HashMap<>();
		for (Event e : eventRepository.findByIdIn(eventIds)) {
			eventById.put(e.getId(), e);
		}
		Map<UUID, Map<UUID, Integer>> staffCountsByEvent = new HashMap<>();
		for (EventStaff staff : staffRepository.findByEventIdInAndLeftAtIsNull(eventIds)) {
			if (staff.getSourceClubId() != null) {
				staffCountsByEvent
					.computeIfAbsent(staff.getEventId(), k -> new HashMap<>())
					.merge(staff.getSourceClubId(), 1, Integer::sum);
			}
		}
		Map<UUID, EventPersonRef> people = peopleOf(invitations);
		boolean canApprove = guard.canScope(clubId, viewerId, "EVT-13", "CLUB", clubId);
		Instant now = Instant.now(clock);
		return invitations.stream()
			.filter(inv -> eventById.containsKey(inv.getEventId()))
			.map(inv -> {
				int staffCount = staffCountsByEvent
					.getOrDefault(inv.getEventId(), Map.of())
					.getOrDefault(inv.getCoHostClubId(), 0);
				return toSharedEvent(inv, eventById.get(inv.getEventId()), people, canApprove, staffCount, now);
			})
			.toList();
	}

	@Transactional
	public SharedEventResponse decideInvitation(
			UUID clubId, UUID invitationId, UUID actorId, CoHostDecisionRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, actorId);
		boolean isBoard = guard.canScope(clubId, actorId, "EVT-13", "CLUB", clubId);
		EventCoHost inv = coHostRepository.findByIdAndCoHostClubId(invitationId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CO_HOST_NOT_FOUND));
		if (!isBoard) {
			throw new BusinessException(ErrorCode.CO_HOST_NOT_FOUND);
		}
		if (!guard.canScope(clubId, actorId, "EVT-13", "CLUB", clubId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.cohost.forbidden.decide");
		}
		requireCoHostVersion(request == null ? null : request.version(), inv.getVersion());

		Event event = eventRepository.findByIdForUpdate(inv.getEventId())
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		Instant now = Instant.now(clock);
		if (inv.getStatus() != EventCoHostStatus.SENT) {
			throw new BusinessException(ErrorCode.CO_HOST_NOT_PENDING);
		}
		if (!event.effectiveStatus(now).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}

		String decision = request == null ? "" : request.decision();
		String note = request == null ? "" : request.note();
		if (!"ACCEPT".equals(decision) && !"DECLINE".equals(decision)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("decision", "Chọn ACCEPT hoặc DECLINE.");
		}
		if ("DECLINE".equals(decision) && (note.length() < REASON_MIN || note.length() > REASON_MAX)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("note", "Từ chối cần ghi chú từ 5 đến 500 ký tự.");
		}
		if ("ACCEPT".equals(decision) && note.length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.event.validation")
				.withFieldError("note", "Ghi chú tối đa 500 ký tự.");
		}

		if ("ACCEPT".equals(decision)) {
			inv.accept(actorId, note, now);
		}
		else {
			inv.decline(actorId, note, now);
		}
		inv = coHostRepository.saveAndFlush(inv);
		audit.record(new com.clubee.server.modules.audit.api.AuditRecord(inv.getHostClubId(), actorId, "DECIDE_CO_HOST", com.clubee.server.modules.audit.api.AuditObjectType.CLUB, inv.getId().toString(), inv.getCoHostClubName(), Map.of("status", "SENT"), Map.of("status", inv.getStatus().name()), note));
		notices.coHostDecided(event, inv, actorId);
		int staffCount = staffCountsByClub(event.getId()).getOrDefault(inv.getCoHostClubId(), 0);
		return toSharedEvent(inv, event, peopleOf(List.of(inv)), true, staffCount, now);
	}

	boolean isCoHostBoardViewer(Event event, UUID viewerId) {
		if (!event.getStatus().isStaffActive()) {
			return false;
		}
		for (EventCoHost ch : coHostRepository.findByEventIdAndStatus(event.getId(), EventCoHostStatus.ACCEPTED)) {
			if (guard.representsCoHost(ch.getCoHostClubId(), viewerId)) {
				return true;
			}
		}
		return false;
	}

	List<UUID> acceptedCoHostClubIds(UUID eventId) {
		return coHostRepository.findByEventIdAndStatus(eventId, EventCoHostStatus.ACCEPTED).stream()
			.map(EventCoHost::getCoHostClubId)
			.distinct()
			.toList();
	}

	private Map<UUID, Integer> staffCountsByClub(UUID eventId) {
		Map<UUID, Integer> counts = new HashMap<>();
		for (EventStaff staff : staffRepository.findByEventIdAndLeftAtIsNull(eventId)) {
			if (staff.getSourceClubId() != null) {
				counts.merge(staff.getSourceClubId(), 1, Integer::sum);
			}
		}
		return counts;
	}

	private Map<UUID, EventPersonRef> peopleOf(List<EventCoHost> items) {
		Set<UUID> ids = new HashSet<>();
		for (EventCoHost ch : items) {
			ids.add(ch.getInvitedBy());
			if (ch.getDecidedBy() != null) {
				ids.add(ch.getDecidedBy());
			}
		}
		return guard.personRefsOf(ids);
	}

	private CoHostResponse toCoHostResponse(
			EventCoHost ch, Map<UUID, Integer> staffCounts, Map<UUID, EventPersonRef> people, boolean canManage) {
		List<String> actions = canManage && ch.getStatus() == EventCoHostStatus.ACCEPTED
			? List.of("REMOVE")
			: List.of();
		return new CoHostResponse(
			ch.getId(),
			new CoHostClubRef(ch.getCoHostClubId(), ch.getCoHostClubName()),
			ch.getStatus().name(),
			ch.getMessage(),
			people.getOrDefault(ch.getInvitedBy(), new EventPersonRef(ch.getInvitedBy(), "")),
			ch.getInvitedAt(),
			ch.getDecidedAt(),
			ch.getDecisionNote(),
			ch.getRemovedAt(),
			ch.getRemoveReason(),
			staffCounts.getOrDefault(ch.getCoHostClubId(), 0),
			actions,
			ch.getVersion());
	}

	private SharedEventResponse toSharedEvent(
			EventCoHost inv,
			Event event,
			Map<UUID, EventPersonRef> people,
			boolean canApprove,
			int staffCount,
			Instant now) {
		boolean active = event.effectiveStatus(now).isStaffActive();
		boolean canDecide = inv.getStatus() == EventCoHostStatus.SENT && active && canApprove;
		List<String> actions = canDecide ? List.of("ACCEPT", "DECLINE") : List.of();
		return new SharedEventResponse(
			inv.getId(),
			new SharedEventResponse.SharedEventRef(
				event.getId(), event.getName(), event.getClubId(), event.getClubName(),
				event.getStartAt(), event.getEndAt(), event.effectiveStatus(now).name()),
			inv.getStatus().name(),
			inv.getMessage(),
			people.getOrDefault(inv.getInvitedBy(), new EventPersonRef(inv.getInvitedBy(), "")),
			inv.getInvitedAt(),
			inv.getDecidedBy() == null ? null : people.getOrDefault(inv.getDecidedBy(), new EventPersonRef(inv.getDecidedBy(), "")),
			inv.getDecidedAt(),
			inv.getDecisionNote(),
			inv.getRemovedAt(),
			inv.getRemoveReason(),
			staffCount,
			actions,
			inv.getVersion(),
			canDecide);
	}

	private static void requireCoHostVersion(Long requested, long current) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.cohost.version");
		}
	}

}
