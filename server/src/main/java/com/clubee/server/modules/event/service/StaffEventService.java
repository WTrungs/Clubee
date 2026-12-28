package com.clubee.server.modules.event.service;

import com.clubee.server.modules.account.api.StaffEventProvider;
import com.clubee.server.modules.account.api.StaffEventSummary;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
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
class StaffEventService implements StaffEventProvider {

	private static final String COLLABORATOR_TITLE = "Cộng tác viên";

	private static final String CO_HOST_TITLE = "Nhân sự CLB đồng tổ chức";

	private static final String CO_HOST_BOARD_TITLE = "Ban chủ nhiệm CLB đồng tổ chức";

	private final EventRepository events;

	private final EventStaffRepository staff;

	private final EventCoHostRepository coHosts;

	private final MembershipQuery memberships;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<StaffEventSummary> staffEventsOf(UUID accountId) {
		List<MembershipView> current = memberships.findCurrentByAccount(accountId);
		Map<UUID, String> titles = titlesByEvent(accountId, current);
		if (titles.isEmpty()) {
			return List.of();
		}
		Set<UUID> ownClubs = current.stream()
			.filter(MembershipView::canAccessClub)
			.map(MembershipView::clubId)
			.collect(Collectors.toSet());
		Instant now = Instant.now(clock);
		return events.findByIdIn(titles.keySet()).stream()
			.filter(event -> !ownClubs.contains(event.getClubId()))
			.filter(event -> event.effectiveStatus(now).isStaffActive())
			.sorted(Comparator.comparing(Event::getStartAt).thenComparing(Event::getId))
			.map(event -> new StaffEventSummary(event.getId(), event.getName(), event.getClubId(), event.getClubName(),
				titles.get(event.getId())))
			.toList();
	}

	private Map<UUID, String> titlesByEvent(UUID accountId, List<MembershipView> current) {
		Map<UUID, String> titles = new HashMap<>();
		for (EventStaff person : staff.findByAccountIdAndLeftAtIsNull(accountId)) {
			if (person.getKind() != EventStaffKind.MEMBER) {
				titles.put(person.getEventId(),
					person.getKind() == EventStaffKind.COLLABORATOR ? COLLABORATOR_TITLE : CO_HOST_TITLE);
			}
		}
		for (MembershipView membership : current) {
			UUID clubId = membership.clubId();
			if (membership.canAccessClub() && guard.canScope(clubId, accountId, "EVT-13", "CLUB", clubId)) {
				coHosts.findByCoHostClubIdOrderByInvitedAtDescIdDesc(clubId).stream()
					.filter(coHost -> coHost.getStatus() == EventCoHostStatus.ACCEPTED)
					.map(EventCoHost::getEventId)
					.forEach(eventId -> titles.putIfAbsent(eventId, CO_HOST_BOARD_TITLE));
			}
		}
		return titles;
	}

}
