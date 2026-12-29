package com.clubee.server.common.persistence;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public record ClubCount(UUID clubId, long total) {

	public static Map<UUID, Integer> byClub(Collection<ClubCount> counts) {
		return counts.stream().collect(Collectors.toMap(ClubCount::clubId, count -> Math.toIntExact(count.total())));
	}

}
