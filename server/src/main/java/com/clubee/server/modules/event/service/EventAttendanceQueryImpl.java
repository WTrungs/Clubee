package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.event.api.EventAttendanceQuery;
import com.clubee.server.modules.event.api.EventGuestSummary;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventAttendanceQueryImpl implements EventAttendanceQuery {

	private final EventRepository eventRepository;

	private final EventRegistrationRepository registrationRepository;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public Optional<EventAttendanceInfo> findEvent(UUID clubId, UUID eventId) {
		Instant now = Instant.now(clock);
		return eventRepository.findByIdAndClubId(eventId, clubId)
			.map(e -> {
				EventStatus eff = e.effectiveStatus(now);
				boolean available = eff != EventStatus.DRAFT
					&& eff != EventStatus.PENDING_APPROVAL
					&& eff != EventStatus.CANCELLED;
				return new EventAttendanceInfo(
					e.getId(), e.getClubId(), e.getClubName(), e.getName(),
					e.getStartAt(), e.getEndAt(), e.getLocation(),
					eff.name(), eff == EventStatus.CLOSED, eff == EventStatus.CANCELLED,
					available, e.getLeadAccountId());
			});
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isOrganizer(UUID clubId, UUID eventId, UUID accountId) {
		Event event = eventRepository.findByIdAndClubId(eventId, clubId).orElse(null);
		if (event == null) {
			return false;
		}
		return guard.isOrganizer(event, accountId);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isEventLeadOrBoard(UUID clubId, UUID eventId, UUID accountId) {
		Event event = eventRepository.findByIdAndClubId(eventId, clubId).orElse(null);
		if (event == null) {
			return false;
		}
		return guard.isEventLead(event, accountId)
			|| (guard.isActiveMember(clubId, accountId) && guard.accessOf(clubId, accountId).isBoardMember());
	}

	@Override
	@Transactional(readOnly = true)
	public List<UUID> seatedMemberIds(UUID eventId) {
		return registrationRepository.findActiveByEventId(eventId).stream()
			.filter(r -> !r.isGuest() && r.getStatus().holdsSeat())
			.map(EventRegistration::getAccountId)
			.distinct()
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<EventGuestSummary> listGuestRegistrations(UUID eventId) {
		return registrationRepository.findActiveByEventId(eventId).stream()
			.filter(EventRegistration::isGuest)
			.map(EventAttendanceQueryImpl::toGuestSummary)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<EventGuestSummary> findGuestRegistration(UUID eventId, UUID registrationId) {
		return registrationRepository.findActiveByEventId(eventId).stream()
			.filter(r -> r.isGuest() && r.getId().equals(registrationId))
			.findFirst()
			.map(EventAttendanceQueryImpl::toGuestSummary);
	}

	private static EventGuestSummary toGuestSummary(EventRegistration r) {
		return new EventGuestSummary(
			r.getId(), r.getGuestFullName(), r.getGuestEmail(), r.getGuestPhone(),
			r.getGuestCode(), r.getStatus().name(), r.getStatus().holdsSeat());
	}

}
