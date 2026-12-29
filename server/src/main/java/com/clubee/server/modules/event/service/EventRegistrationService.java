package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.AccountProfileQuery;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.club.api.ClubMembershipPolicyQuery;
import com.clubee.server.modules.event.dto.EventPersonRef;
import com.clubee.server.modules.event.dto.EventRegistrationRowResponse;
import com.clubee.server.modules.event.dto.MyEventRegistrationResponse;
import com.clubee.server.modules.event.entity.CancelKind;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventSearchText;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventRegistrationService {

	private final EventRepository eventRepository;

	private final EventRegistrationRepository registrationRepository;

	private final EventService eventService;

	private final EventGuard guard;

	private final ClubMembershipPolicyQuery clubPolicies;

	private final AccountProfileQuery profiles;

	private final EventNotices notices;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<EventRegistrationRowResponse> list(
			UUID clubId, UUID eventId, UUID viewerId, String q, String statusFilter, int page, int size) {
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> {
				guard.requireRosterMember(clubId, viewerId);
				return new BusinessException(ErrorCode.EVENT_NOT_FOUND);
			});
		boolean coHostBoard = eventService.findCoHostBoardClub(event, viewerId) != null;
		if (!coHostBoard && !guard.isRosterMember(clubId, viewerId) && !guard.isEventStaff(event, viewerId)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		if (!coHostBoard && !guard.isOrganizer(event, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.staff");
		}
		List<EventRegistration> active = registrationRepository.findActiveByEventId(eventId);
		Set<UUID> memberIds = new HashSet<>();
		for (EventRegistration reg : active) {
			if (reg.getAccountId() != null) {
				memberIds.add(reg.getAccountId());
			}
		}
		Map<UUID, EventPersonRef> people = guard.personRefsOf(memberIds);
		Map<UUID, String> studentIds = studentIdsOf(event, viewerId, memberIds);
		String keyword = q == null ? "" : EventSearchText.normalize(q);
		String status = statusFilter == null || statusFilter.isBlank() ? null : statusFilter.strip();

		int waitlistCounter = 0;
		List<EventRegistrationRowResponse> rows = new ArrayList<>();
		for (EventRegistration reg : active) {
			Integer waitlistPos = null;
			if (reg.getStatus() == EventRegistrationStatus.WAITLISTED) {
				waitlistCounter++;
				waitlistPos = waitlistCounter;
			}
			if (status != null && !reg.getStatus().name().equals(status)) {
				continue;
			}
			EventPersonRef attendee = reg.isGuest()
				? new EventPersonRef(reg.getId(), reg.getGuestFullName())
				: people.getOrDefault(reg.getAccountId(), new EventPersonRef(reg.getAccountId(), ""));
			if (!keyword.isEmpty() && !EventSearchText.normalize(attendee.fullName()).contains(keyword)) {
				continue;
			}
			rows.add(new EventRegistrationRowResponse(
				reg.getId(),
				attendee,
				reg.isGuest(),
				reg.getStatus().name(),
				waitlistPos,
				reg.getRegisteredAt(),
				reg.getPromotedAt(),
				reg.isGuest() ? null : studentIds.get(reg.getAccountId())));
		}

		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 200);
		int total = rows.size();
		int from = Math.min(safePage * safeSize, total);
		int to = Math.min(from + safeSize, total);
		int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
		return new PageResponse<>(rows.subList(from, to), safePage, safeSize, total, totalPages);
	}

	private Map<UUID, String> studentIdsOf(Event event, UUID viewerId, Set<UUID> memberIds) {
		if (memberIds.isEmpty() || !guard.can(event, viewerId, "MEM-01") || !clubPolicies.find(event.getClubId())
				.map(ClubMembershipPolicy::collectsStudentId).orElse(false)) {
			return Map.of();
		}
		return profiles.profilesOf(memberIds).values().stream()
			.filter(profile -> profile.studentInfo() != null && profile.studentInfo().studentId() != null)
			.collect(Collectors.toMap(AccountProfile::id, profile -> profile.studentInfo().studentId()));
	}

	@Transactional
	public MyEventRegistrationResponse register(UUID clubId, UUID eventId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!guard.isActiveMember(clubId, accountId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.register");
		}
		Instant now = Instant.now(clock);
		if (!event.isRegistrationOpen(now)) {
			throw new BusinessException(ErrorCode.REGISTRATION_CLOSED);
		}
		if (registrationRepository.findActiveMember(eventId, accountId).isPresent()) {
			throw new BusinessException(ErrorCode.ALREADY_REGISTERED);
		}

		long taken = seatsTaken(eventId);
		EventRegistrationStatus status = event.getCapacity() == null || taken < event.getCapacity()
			? EventRegistrationStatus.CONFIRMED
			: EventRegistrationStatus.WAITLISTED;
		EventRegistration saved = registrationRepository.save(
			EventRegistration.forMember(eventId, clubId, accountId, status, now));
		List<EventRegistration> active = registrationRepository.findActiveByEventId(eventId);
		ClubActivitySettings settings = guard.activitySettingsOf(clubId);
		return eventService.toMyRegistration(event, saved, active, settings, now);
	}

	@Transactional
	public MyEventRegistrationResponse cancel(UUID clubId, UUID eventId, UUID registrationId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventRegistration reg = registrationRepository.findByIdAndEventIdAndClubId(registrationId, eventId, clubId)
			.filter(r -> accountId.equals(r.getAccountId()))
			.orElseThrow(() -> new BusinessException(ErrorCode.REGISTRATION_NOT_FOUND));
		if (reg.getStatus() == EventRegistrationStatus.CANCELLED) {
			throw new BusinessException(ErrorCode.REGISTRATION_CANCELLED);
		}
		Instant now = Instant.now(clock);
		ClubActivitySettings settings = guard.activitySettingsOf(clubId);
		Instant cancelDeadline = EventService.cancelDeadlineOf(event, reg, settings);
		if (event.effectiveStatus(now).isLocked() || !now.isBefore(event.getStartAt())) {
			throw new BusinessException(ErrorCode.REGISTRATION_LOCKED);
		}
		if (!now.isBefore(cancelDeadline)) {
			throw new BusinessException(ErrorCode.CANCEL_DEADLINE_PASSED)
				.withDetail("error.event.cancelPastDeadline", DateText.dateTime(cancelDeadline));
		}

		boolean heldSeat = reg.getStatus().holdsSeat();
		reg.cancel(CancelKind.SELF, now);
		registrationRepository.save(reg);
		if (heldSeat) {
			promoteNextWaitlisted(event, now);
		}
		return new MyEventRegistrationResponse(
			reg.getId(), reg.getStatus().name(), null, reg.getRegisteredAt(),
			reg.getPromotedAt(), reg.getReconfirmDeadline(), cancelDeadline, List.of());
	}

	@Transactional(noRollbackFor = BusinessException.class)
	public MyEventRegistrationResponse reconfirm(UUID clubId, UUID eventId, UUID registrationId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Event event = eventRepository.findByIdAndClubIdForUpdate(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventRegistration reg = registrationRepository.findByIdAndEventIdAndClubId(registrationId, eventId, clubId)
			.filter(r -> accountId.equals(r.getAccountId()))
			.orElseThrow(() -> new BusinessException(ErrorCode.REGISTRATION_NOT_FOUND));
		if (reg.getCancelKind() == CancelKind.RECONFIRM_EXPIRED) {
			throw reconfirmExpired(event, reg);
		}
		if (reg.getStatus() == EventRegistrationStatus.CANCELLED) {
			throw new BusinessException(ErrorCode.REGISTRATION_CANCELLED);
		}
		if (reg.getStatus() != EventRegistrationStatus.RECONFIRM_PENDING) {
			throw new BusinessException(ErrorCode.NOT_RECONFIRM_PENDING);
		}
		Instant now = Instant.now(clock);
		if (event.effectiveStatus(now).isLocked() || !now.isBefore(event.getStartAt())) {
			throw new BusinessException(ErrorCode.REGISTRATION_LOCKED);
		}
		if (reg.getReconfirmDeadline() != null && !now.isBefore(reg.getReconfirmDeadline())) {
			expireReconfirmation(event, reg, now);
			promoteNextWaitlisted(event, now);
			throw reconfirmExpired(event, reg);
		}
		reg.reconfirm();
		registrationRepository.save(reg);
		List<EventRegistration> active = registrationRepository.findActiveByEventId(eventId);
		ClubActivitySettings settings = guard.activitySettingsOf(clubId);
		return eventService.toMyRegistration(event, reg, active, settings, now);
	}

	private static BusinessException reconfirmExpired(Event event, EventRegistration reg) {
		Instant deadline = reg.getReconfirmDeadline() == null ? event.getStartAt() : reg.getReconfirmDeadline();
		return new BusinessException(ErrorCode.RECONFIRM_DEADLINE_PASSED)
			.withDetail("error.event.reconfirm.expired", DateText.dateTime(deadline));
	}

	long seatsTaken(UUID eventId) {
		return registrationRepository.findActiveByEventId(eventId).stream()
			.filter(r -> r.getStatus().holdsSeat())
			.count();
	}

	void expireReconfirmation(Event event, EventRegistration reg, Instant now) {
		reg.cancel(CancelKind.RECONFIRM_EXPIRED, now);
		registrationRepository.save(reg);
		notices.reconfirmExpired(event, reg);
	}

	void promoteNextWaitlisted(Event event, Instant now) {
		if (event.getCapacity() == null) {
			return;
		}
		if (seatsTaken(event.getId()) >= event.getCapacity()) {
			return;
		}
		List<EventRegistration> waitlist = registrationRepository
			.findByEventIdAndStatusOrderByRegisteredAtAscIdAsc(event.getId(), EventRegistrationStatus.WAITLISTED);
		if (!waitlist.isEmpty()) {
			EventRegistration next = waitlist.getFirst();
			next.promote(now);
			registrationRepository.save(next);
			notices.promoted(event, next);
		}
	}

}
