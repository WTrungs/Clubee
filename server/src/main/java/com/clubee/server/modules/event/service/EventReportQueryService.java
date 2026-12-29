package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.api.EventReportAccess;
import com.clubee.server.modules.event.api.EventReportQuery;
import com.clubee.server.modules.event.api.EventReportSource;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventStatisticsRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.RegistrationStatusCount;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventReportQueryService implements EventReportQuery {

	static final String LEAD = "LEAD";

	private final EventRepository eventRepository;

	private final EventStatisticsRepository statisticsRepository;

	private final EventStaffRepository staffRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final EventService eventService;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public EventReportAccess requireAccess(UUID clubId, UUID eventId, UUID viewerId) {
		Instant now = Instant.now(clock);
		Event event = eventRepository.findByIdAndClubId(eventId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		EventStatus status = event.effectiveStatus(now);
		boolean viewsReport = eventService.canViewReport(event, status, viewerId);
		boolean viewsEvent = guard.isRosterMember(clubId, viewerId)
			? eventService.canViewEvent(event, viewerId, now) : viewsReport;
		if (!viewsEvent) {
			throw new BusinessException(ErrorCode.EVENT_NOT_FOUND);
		}
		if (!viewsReport) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.event.forbidden.report");
		}
		return new EventReportAccess(eventId, clubId, event.getName(), guard.isBoardMember(clubId, viewerId)
			|| (status.isStaffActive() && guard.isEventLead(event, viewerId)));
	}

	@Override
	@Transactional(readOnly = true)
	public EventReportSource sourceOf(EventReportAccess access) {
		Event event = eventRepository.findByIdAndClubId(access.eventId(), access.clubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		List<EventSubcommittee> subcommittees = subcommitteeRepository
			.findByEventIdOrderByCreatedAtAscIdAsc(event.getId());
		return new EventReportSource(registrationsOf(event),
			subcommittees.stream()
				.map(item -> new EventReportSource.Subcommittee(item.getId(), item.getName()))
				.toList(),
			crewOf(event, subcommittees));
	}

	private EventReportSource.Registrations registrationsOf(Event event) {
		Map<EventRegistrationStatus, RegistrationStatusCount> counts = statisticsRepository
			.countRegistrations(event.getId()).stream()
			.collect(Collectors.toMap(RegistrationStatusCount::status, count -> count));
		long guests = counts.values().stream()
			.filter(count -> count.status() != EventRegistrationStatus.CANCELLED)
			.mapToLong(RegistrationStatusCount::guests)
			.sum();
		return new EventReportSource.Registrations(event.getCapacity(),
			totalOf(counts, EventRegistrationStatus.CONFIRMED), totalOf(counts, EventRegistrationStatus.WAITLISTED),
			totalOf(counts, EventRegistrationStatus.RECONFIRM_PENDING),
			totalOf(counts, EventRegistrationStatus.CANCELLED), guests);
	}

	private static long totalOf(Map<EventRegistrationStatus, RegistrationStatusCount> counts,
		EventRegistrationStatus status) {
		RegistrationStatusCount count = counts.get(status);
		return count == null ? 0 : count.total();
	}

	private List<EventReportSource.CrewMember> crewOf(Event event, List<EventSubcommittee> subcommittees) {
		Map<UUID, List<EventStaff>> staffByAccount = staffRepository.findByEventIdAndLeftAtIsNull(event.getId())
			.stream()
			.filter(staff -> !staff.getAccountId().equals(event.getLeadAccountId()))
			.sorted(Comparator.comparing(EventStaff::getJoinedAt).thenComparing(EventStaff::getAccountId))
			.collect(Collectors.groupingBy(EventStaff::getAccountId, LinkedHashMap::new, Collectors.toList()));
		List<EventReportSource.CrewMember> crew = new ArrayList<>();
		if (event.getLeadAccountId() != null) {
			crew.add(new EventReportSource.CrewMember(event.getLeadAccountId(), null, LEAD));
		}
		staffByAccount.forEach((accountId, rows) -> crew.add(new EventReportSource.CrewMember(accountId,
			subcommittees.stream()
				.filter(item -> rows.stream().anyMatch(staff -> staff.getSubcommitteeId().equals(item.getId())))
				.map(EventSubcommittee::getName)
				.collect(Collectors.joining(", ")),
			rows.stream().map(EventStaff::getKind).min(Comparator.naturalOrder()).orElseThrow().name())));
		return crew;
	}

}
