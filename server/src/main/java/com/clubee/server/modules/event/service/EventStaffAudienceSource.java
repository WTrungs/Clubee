package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import com.clubee.server.modules.notification.api.AudienceGroup;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EventStaffAudienceSource implements AnnouncementAudienceSource {

	private final EventRepository events;

	private final EventSubcommitteeRepository subcommittees;

	private final EventStaffRepository staff;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	public AnnouncementAudienceKind kind() {
		return AnnouncementAudienceKind.EVENT_STAFF;
	}

	@Override
	public List<AudienceGroup> groupsFor(UUID clubId, UUID accountId) {
		Instant now = clock.instant();
		boolean clubWide = guard.canScope(clubId, accountId, "NOT-01", "CLUB", clubId);
		Set<UUID> staffed = clubWide ? Set.of() : staff.findByAccountIdAndLeftAtIsNull(accountId).stream()
			.map(EventStaff::getEventId)
			.collect(Collectors.toSet());
		return events.findByClubIdOrderByStartAtDescIdDesc(clubId).reversed().stream()
			.filter(event -> event.effectiveStatus(now).isStaffActive())
			.filter(event -> clubWide || (accountId.equals(event.getLeadAccountId()) || staffed.contains(event.getId()))
				&& guard.can(event, accountId, "NOT-01"))
			.map(event -> new AudienceGroup(kind(), event.getId(), "BTC " + event.getName(), crewOf(event)))
			.toList();
	}

	@Override
	public boolean contains(UUID clubId, UUID scopeId, UUID accountId) {
		return events.findByIdAndClubId(scopeId, clubId)
			.filter(event -> crewOf(event).contains(accountId))
			.filter(event -> guard.isRosterMember(clubId, accountId)
				|| event.effectiveStatus(clock.instant()).isStaffActive())
			.isPresent();
	}

	private List<UUID> crewOf(Event event) {
		return Stream.of(Stream.of(event.getLeadAccountId()),
				subcommittees.findByEventIdOrderByCreatedAtAscIdAsc(event.getId()).stream()
					.map(EventSubcommittee::getLeadAccountId),
				staff.findByEventIdAndLeftAtIsNull(event.getId()).stream().map(EventStaff::getAccountId))
			.flatMap(accounts -> accounts)
			.filter(Objects::nonNull)
			.distinct()
			.toList();
	}

}
