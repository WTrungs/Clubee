package com.clubee.server.modules.event.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class EventActivityQueryIT {

	private static final Instant NOW = Instant.parse("2026-03-01T03:00:00Z");

	private static final int[][] TIMES = {{-2, -1}, {-2, 0}, {-1, 1}, {0, 1}, {1, 2}};

	private static final Integer[] DEADLINES = {null, -1, 0, 1};

	private static final Comparator<Event> BY_START = Comparator.comparing(Event::getStartAt)
		.thenComparing(event -> event.getId().toString());

	private final UUID clubId = UUID.randomUUID();

	private final List<Event> events = new ArrayList<>();

	@Autowired
	private EventActivityRepository repository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private EventRegistrationRepository registrationRepository;

	@BeforeEach
	void createEventsAroundEveryBoundary() {
		for (EventStatus status : EventStatus.values()) {
			for (int[] times : TIMES) {
				for (Integer deadline : DEADLINES) {
					events.add(save(clubId, status, times, deadline, true, true));
				}
				events.add(save(clubId, status, times, null, true, false));
				events.add(save(clubId, status, times, null, false, true));
				events.add(save(clubId, status, times, null, false, false));
			}
		}
		save(UUID.randomUUID(), EventStatus.REGISTRATION_OPEN, TIMES[4], null, true, true);
		save(UUID.randomUUID(), EventStatus.ENDED, TIMES[0], null, true, true);
	}

	@Test
	void acceptingGuestsMatchesTheRegistrationRule() {
		List<Event> expected = matching(event -> event.isOpenToGuests() && event.isRegistrationOpen(NOW));

		assertThat(expected).isNotEmpty();
		assertThat(repository.findAcceptingGuests(List.of(clubId), NOW)).containsExactlyInAnyOrderElementsOf(expected);
		assertThat(repository.findAcceptingGuests(List.of(), NOW)).isEmpty();
	}

	@Test
	void ongoingMatchesTheEffectiveStatus() {
		List<Event> expected = matching(
			event -> event.isPublicActivity() && event.effectiveStatus(NOW) == EventStatus.ONGOING);

		assertThat(expected).isNotEmpty();
		assertThat(repository.findOngoingPublic(clubId, NOW)).containsExactlyElementsOf(expected);
	}

	@Test
	void pastMatchesTheEffectiveStatusAcrossPages() {
		List<Event> expected = matching(event -> event.isPublicActivity()
			&& List.of(EventStatus.ENDED, EventStatus.CLOSED).contains(event.effectiveStatus(NOW))).reversed();

		Page<Event> first = repository.findPastPublic(clubId, NOW, PageRequest.of(0, 6));

		assertThat(first.getTotalElements()).isEqualTo(expected.size());
		assertThat(IntStream.range(0, first.getTotalPages())
			.mapToObj(page -> repository.findPastPublic(clubId, NOW, PageRequest.of(page, 6)))
			.flatMap(page -> page.getContent().stream()))
			.containsExactlyElementsOf(expected);
	}

	@Test
	void unclosedNamesLeaveOutOnlyClosedAndCancelledEvents() {
		List<Event> expected = matching(
			event -> event.getStatus() != EventStatus.CLOSED && event.getStatus() != EventStatus.CANCELLED);

		assertThat(repository.findUnclosedNames(clubId, Set.of()))
			.containsExactlyElementsOf(expected.stream().map(Event::getName).toList());
		assertThat(repository.findUnclosedNames(UUID.randomUUID(), Set.of())).isEmpty();
	}

	@Test
	void unclosedNamesKeepCancelledEventsWhoseFundIsNotSettled() {
		Set<UUID> unsettled = matching(event -> event.getStatus() == EventStatus.CANCELLED).stream()
			.limit(1)
			.map(Event::getId)
			.collect(Collectors.toSet());
		List<Event> expected = matching(event -> unsettled.contains(event.getId())
			|| (event.getStatus() != EventStatus.CLOSED && event.getStatus() != EventStatus.CANCELLED));

		assertThat(unsettled).hasSize(1);
		assertThat(repository.findUnclosedNames(clubId, unsettled))
			.containsExactlyElementsOf(expected.stream().map(Event::getName).toList());
	}

	@Test
	void seatsAreCountedPerEventForTheGivenStatuses() {
		UUID first = events.get(0).getId();
		UUID second = events.get(1).getId();
		UUID empty = events.get(2).getId();
		for (EventRegistrationStatus status : EventRegistrationStatus.values()) {
			register(first, status);
		}
		register(first, EventRegistrationStatus.CONFIRMED);
		register(second, EventRegistrationStatus.RECONFIRM_PENDING);

		assertThat(repository.countSeats(List.of(first, second, empty),
			List.of(EventRegistrationStatus.CONFIRMED, EventRegistrationStatus.RECONFIRM_PENDING)))
			.containsExactlyInAnyOrder(new EventSeatCount(first, 3), new EventSeatCount(second, 1));
	}

	private List<Event> matching(Predicate<Event> rule) {
		return events.stream().filter(rule).sorted(BY_START).toList();
	}

	private void register(UUID eventId, EventRegistrationStatus status) {
		registrationRepository.save(EventRegistration.forMember(eventId, clubId, UUID.randomUUID(), status, NOW));
	}

	private Event save(UUID owner, EventStatus status, int[] times, Integer deadline, boolean openToGuests,
		boolean publicActivity) {
		UUID leadId = UUID.randomUUID();
		return eventRepository.save(Event.create(owner, "CLB Guitar", status.name(), "Nội dung", at(times[0]),
			at(times[1]), EventFormat.OFFLINE, "Phòng A", null, 50, deadline == null ? null : at(deadline),
			openToGuests, publicActivity, status, leadId, leadId, leadId));
	}

	private static Instant at(int hours) {
		return NOW.plus(Duration.ofHours(hours));
	}

}
