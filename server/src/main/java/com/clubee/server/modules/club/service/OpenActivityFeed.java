package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.OpenActivity;
import com.clubee.server.modules.club.api.OpenActivitySource;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.club.api.OpenRecruitment;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class OpenActivityFeed {

	private final List<OpenActivitySource> sources;

	List<OpenActivity> open(Collection<UUID> clubIds, OpenActivityType type) {
		if (clubIds.isEmpty()) {
			return List.of();
		}
		return sources.stream()
			.filter(source -> type == null || source.type() == type)
			.<OpenActivity>flatMap(source -> source.open(clubIds).stream())
			.toList();
	}

	List<OpenEvent> events(Collection<UUID> clubIds) {
		return open(clubIds, OpenActivityType.EVENT).stream()
			.map(OpenEvent.class::cast)
			.sorted(Comparator.comparing(OpenEvent::startAt).thenComparing(OpenEvent::id))
			.toList();
	}

	List<OpenRecruitment> recruitments(Collection<UUID> clubIds) {
		return open(clubIds, OpenActivityType.RECRUITMENT).stream()
			.map(OpenRecruitment.class::cast)
			.sorted(Comparator.comparing(OpenRecruitment::closesAt).thenComparing(OpenRecruitment::id))
			.toList();
	}

}
