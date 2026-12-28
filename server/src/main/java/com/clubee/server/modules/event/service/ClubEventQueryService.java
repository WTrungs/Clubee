package com.clubee.server.modules.event.service;

import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.account.api.StaffEventProvider;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.PublicActivity;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventActivityRepository;
import com.clubee.server.modules.finance.api.EventFunds;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubEventQueryService implements ClubEventQuery {

	private final EventActivityRepository repository;

	private final EventFunds eventFunds;

	private final StaffEventProvider staffEvents;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<PublicActivity> ongoingActivities(UUID clubId) {
		Instant now = Instant.now(clock);
		return repository.findOngoingPublic(clubId, now).stream()
			.filter(event -> event.effectiveStatus(now) == EventStatus.ONGOING)
			.map(ClubEventQueryService::toActivity)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Page<PublicActivity> pastActivities(UUID clubId, int page, int size) {
		return repository.findPastPublic(clubId, Instant.now(clock), Pages.request(page, size, Sort.unsorted()))
			.map(ClubEventQueryService::toActivity);
	}

	@Override
	@Transactional(readOnly = true)
	public List<String> unclosedEventNames(UUID clubId) {
		return repository.findUnclosedNames(clubId, eventFunds.unsettledEventIds(clubId));
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isGuest(UUID clubId, UUID accountId) {
		return staffEvents.staffEventsOf(accountId).stream().anyMatch(event -> event.clubId().equals(clubId));
	}

	private static PublicActivity toActivity(Event event) {
		return new PublicActivity(event.getId(), event.getName(), event.getDescription(), event.getStartAt(),
			event.getEndAt(), event.getFormat().name(), event.getLocation());
	}

}
