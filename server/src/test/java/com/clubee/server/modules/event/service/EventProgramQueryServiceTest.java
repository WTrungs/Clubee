package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.event.api.EventProgram;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventActivityRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EventProgramQueryServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private EventActivityRepository repository;

	@Test
	void keepsOnlyApprovedOpenAndRunningEvents() {
		List<Event> events = Arrays.stream(EventStatus.values()).map(EventProgramQueryServiceTest::event).toList();
		when(repository.findUnfinished(CLUB_ID, NOW)).thenReturn(events);
		EventProgramQueryService service =
			new EventProgramQueryService(repository, Clock.fixed(NOW, ClockConfig.ZONE));

		assertThat(service.approvedPrograms(CLUB_ID)).extracting(EventProgram::name)
			.containsExactly("APPROVED", "REGISTRATION_OPEN", "ONGOING");
	}

	private static Event event(EventStatus status) {
		Event event = Event.create(CLUB_ID, "CLB Guitar", status.name(), "", NOW.minus(Duration.ofHours(1)),
			NOW.plus(Duration.ofHours(2)), EventFormat.OFFLINE, "Hội trường", null, null, null, false, false,
			status, UUID.randomUUID(), null, null);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		return event;
	}

}
