package com.clubee.server.modules.club.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.club.api.OpenActivity;
import com.clubee.server.modules.club.api.OpenActivitySource;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.club.api.OpenRecruitment;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

class FakeActivitySource implements OpenActivitySource {

	static final Instant NOW = ClubFixtures.CLOCK.instant();

	final List<Set<UUID>> asked = new ArrayList<>();

	private final OpenActivityType type;

	private List<OpenActivity> activities = List.of();

	FakeActivitySource(OpenActivityType type) {
		this.type = type;
	}

	void holds(OpenActivity... held) {
		activities = List.of(held);
	}

	@Override
	public OpenActivityType type() {
		return type;
	}

	@Override
	public List<OpenActivity> open(Collection<UUID> clubIds) {
		assertThat(clubIds).isNotEmpty();
		asked.add(Set.copyOf(clubIds));
		return activities.stream().filter(activity -> clubIds.contains(activity.clubId())).toList();
	}

	static OpenEvent event(UUID clubId, String name, int startsInDays, Integer deadlineInDays) {
		Instant startAt = NOW.plus(Duration.ofDays(startsInDays));
		return new OpenEvent(UUID.randomUUID(), clubId, name, startAt, startAt.plusSeconds(3600), "ONLINE", " ", 50, 12,
			deadlineInDays == null ? null : NOW.plus(Duration.ofDays(deadlineInDays)));
	}

	static OpenRecruitment recruitment(UUID clubId, String name, int closesInDays) {
		return new OpenRecruitment(UUID.randomUUID(), clubId, name, NOW.plus(Duration.ofDays(closesInDays)),
			List.of(new OpenRecruitment.Department(UUID.randomUUID(), "Ban Chuyên môn", 5)));
	}

}
