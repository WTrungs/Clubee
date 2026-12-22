package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.club.api.ClubDirectory;
import com.clubee.server.modules.event.dto.CoHostClubRef;
import com.clubee.server.modules.event.dto.CoHostDecisionRequest;
import com.clubee.server.modules.event.dto.CoHostResponse;
import com.clubee.server.modules.event.dto.InviteCoHostRequest;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.RemoveCoHostRequest;
import com.clubee.server.modules.event.dto.SharedEventResponse;
import com.clubee.server.modules.event.entity.CoHostStatus;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.report.api.AuditEntry;
import com.clubee.server.modules.report.api.AuditLog;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class EventCoHostService {
	private final EventCoHostRepository invitations;
	private final EventRepository events;
	private final EventStaffRepository staff;
	private final EventSubcommitteeRepository subcommittees;
	private final EventGuard guard;
	private final ClubDirectory clubs;
	private final ClubMutationLock locks;
	private final AuditLog audit;
	private final JsonMapper json;
	private final Clock clock;
	private final com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;

	@Transactional(readOnly = true)
	public List<CoHostResponse> list(UUID clubId, UUID eventId, UUID actorId) {
		var event = events.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.isOrganizer(event, actorId)) throw new BusinessException(ErrorCode.FORBIDDEN);
		return invitations.findByEventIdOrderByInvitedAtDescIdDesc(eventId).stream()
			.map(invitation -> response(event, invitation, actorId)).toList();
	}

	@Transactional
	public CoHostResponse invite(UUID clubId, UUID eventId, UUID actorId, InviteCoHostRequest request) {
		locks.acquire(clubId);
		var event = events.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		requireManage(event, actorId);
		requireActive(event);
		if (request.clubId() == null || clubId.equals(request.clubId()) || request.message().length() > 500) {
			throw new BusinessException(ErrorCode.VALIDATION);
		}
		var guest = clubs.find(request.clubId()).orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION));
		if (invitations.existsByEventIdAndGuestClubIdAndStatusIn(eventId, guest.id(),
				List.of(CoHostStatus.SENT, CoHostStatus.ACCEPTED))) {
			throw new BusinessException(ErrorCode.CO_HOST_EXISTS);
		}
		var invitation = invitations.saveAndFlush(EventCoHost.invite(eventId, clubId, guest.id(), guest.name(),
			actorId, request.message(), Instant.now(clock)));
		record(invitation, actorId, "INVITE_CO_HOST", null, null);
		return response(event, invitation, actorId);
	}

	@Transactional(readOnly = true)
	public List<SharedEventResponse> incoming(UUID clubId, UUID actorId) {
		guard.requireRosterMember(clubId, actorId);
		if (!guard.canScope(clubId, actorId, "EVT-13", "CLUB", clubId)) throw new BusinessException(ErrorCode.FORBIDDEN);
		return invitations.findByGuestClubIdOrderByInvitedAtDescIdDesc(clubId).stream()
			.map(invitation -> shared(eventOf(invitation), invitation, actorId)).toList();
	}

	@Transactional
	public SharedEventResponse decide(UUID clubId, UUID invitationId, UUID actorId, CoHostDecisionRequest request) {
		locks.acquire(clubId);
		if (!guard.isRosterMember(clubId, actorId)) throw new BusinessException(ErrorCode.CO_HOST_NOT_FOUND);
		if (!guard.canScope(clubId, actorId, "EVT-13", "CLUB", clubId)) throw new BusinessException(ErrorCode.CO_HOST_NOT_FOUND);
		var invitation = invitations.findByIdAndGuestClubId(invitationId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CO_HOST_NOT_FOUND));
		var event = events.findByIdForUpdate(invitation.getEventId())
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventGuard.requireVersion(request.version(), invitation.getVersion());
		if (invitation.getStatus() != CoHostStatus.SENT) throw new BusinessException(ErrorCode.CO_HOST_NOT_PENDING);
		requireActive(event);
		boolean accept = "ACCEPT".equals(request.decision());
		if ((!accept && !"DECLINE".equals(request.decision()))
				|| (request.note() != null && request.note().length() > 500)
				|| (!accept && (request.note() == null || request.note().length() < 5))) {
			throw new BusinessException(ErrorCode.VALIDATION);
		}
		String before = snapshot(invitation);
		invitation.decide(accept, actorId, request.note(), Instant.now(clock));
		invitations.saveAndFlush(invitation);
		record(invitation, actorId, "DECIDE_CO_HOST", request.note(), before);
		return shared(event, invitation, actorId);
	}

	@Transactional
	public CoHostResponse remove(UUID clubId, UUID eventId, UUID invitationId, UUID actorId, RemoveCoHostRequest request) {
		locks.acquire(clubId);
		var event = events.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		requireManage(event, actorId);
		var invitation = invitations.findByIdAndEventId(invitationId, eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CO_HOST_NOT_FOUND));
		EventGuard.requireVersion(request.version(), invitation.getVersion());
		requireActive(event);
		if (invitation.getStatus() != CoHostStatus.ACCEPTED) throw new BusinessException(ErrorCode.CO_HOST_NOT_ACTIVE);
		if (request.reason().length() < 5 || request.reason().length() > 500) throw new BusinessException(ErrorCode.VALIDATION);
		String before = snapshot(invitation);
		Instant now = Instant.now(clock);
		var removed = staff.findByEventIdAndLeftAtIsNull(eventId).stream()
			.filter(person -> invitationId.equals(person.getCoHostId())).toList();
		Set<UUID> people = removed.stream().map(person -> person.getAccountId()).collect(Collectors.toSet());
		for (var person : removed) {
			person.leave(now);
			staff.save(person);
		}
		for (var sub : subcommittees.findByEventIdOrderByCreatedAtAscIdAsc(eventId)) {
			if (sub.getLeadAccountId() != null && people.contains(sub.getLeadAccountId())) {
				audit.record(new AuditEntry(clubId, actorId, "REVOKE_SUBCOMMITTEE_LEAD", "SUBCOMMITTEE",
					sub.getId(), request.reason(), json.writeValueAsString(Map.of("leadAccountId", sub.getLeadAccountId(),
						"leadName", guard.fullNameOf(sub.getLeadAccountId()), "name", sub.getName())), "{}"));
				sub.assignLead(null);
				subcommittees.save(sub);
				positionRecorder.finishScope(clubId, actorId, sub.getId(), request.reason());
			}
		}
		invitation.remove(request.reason(), now);
		invitations.saveAndFlush(invitation);
		record(invitation, actorId, "REMOVE_CO_HOST", request.reason(), before);
		return response(event, invitation, actorId);
	}

	private CoHostResponse response(Event event, EventCoHost invitation, UUID viewerId) {
		var actions = invitation.getStatus() == CoHostStatus.ACCEPTED
			&& event.effectiveStatus(Instant.now(clock)).isStaffActive() && guard.can(event, viewerId, "EVT-12")
			? List.of("REMOVE") : List.<String>of();
		return new CoHostResponse(invitation.getId(), new CoHostClubRef(invitation.getGuestClubId(), invitation.getGuestClubName()),
			invitation.getStatus(), invitation.getMessage(), person(invitation.getInvitedBy()),
			invitation.getInvitedAt(), invitation.getDecidedAt(), invitation.getDecisionNote(), invitation.getRemovedAt(),
			invitation.getRemoveReason(), count(invitation), actions, invitation.getVersion());
	}

	private SharedEventResponse shared(Event event, EventCoHost invitation, UUID viewerId) {
		var actions = invitation.getStatus() == CoHostStatus.SENT && event.effectiveStatus(Instant.now(clock)).isStaffActive()
			&& guard.canScope(invitation.getGuestClubId(), viewerId, "EVT-13", "CLUB", invitation.getGuestClubId())
			? List.of("ACCEPT", "DECLINE") : List.<String>of();
		return new SharedEventResponse(invitation.getId(), new SharedEventResponse.EventRef(event.getId(), event.getName(),
			event.getClubId(), event.getClubName(), event.getStartAt(), event.getEndAt(), event.effectiveStatus(Instant.now(clock))),
			invitation.getStatus(), invitation.getMessage(), person(invitation.getInvitedBy()),
			invitation.getInvitedAt(), invitation.getDecidedBy() == null ? null : person(invitation.getDecidedBy()),
			invitation.getDecidedAt(), invitation.getDecisionNote(), invitation.getRemovedAt(), invitation.getRemoveReason(), count(invitation),
			actions, invitation.getVersion(), !actions.isEmpty());
	}

	private long count(EventCoHost invitation) {
		return staff.findByEventIdAndLeftAtIsNull(invitation.getEventId()).stream()
			.filter(person -> invitation.getId().equals(person.getCoHostId())).map(person -> person.getAccountId()).distinct().count();
	}

	private EventPersonRef person(UUID accountId) {
		return guard.personRefsOf(List.of(accountId))
			.getOrDefault(accountId, new EventPersonRef(accountId, "Người dùng không còn tồn tại"));
	}

	private Event eventOf(EventCoHost invitation) {
		return events.findByIdAndClubId(invitation.getEventId(), invitation.getHostClubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
	}

	private void requireManage(Event event, UUID actorId) {
		if (!guard.can(event, actorId, "EVT-12")) throw new BusinessException(ErrorCode.FORBIDDEN);
	}

	private void requireActive(Event event) {
		if (!event.effectiveStatus(Instant.now(clock)).isStaffActive()) throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
	}

	private String snapshot(EventCoHost invitation) {
		return json.writeValueAsString(invitation);
	}

	private void record(EventCoHost invitation, UUID actorId, String action, String reason, String before) {
		audit.record(new AuditEntry(invitation.getHostClubId(), actorId, action, "CO_HOST", invitation.getId(),
			reason, before, snapshot(invitation)));
	}
}
