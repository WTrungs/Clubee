package com.clubee.server.modules.contribution.entity;

import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.EventRole;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public record ContributionRules(Map<AttendanceMark, Integer> attendance, int taskDone, int taskLatePenalty,
	Map<EventRole, Integer> eventRoles) {

	public static final int MIN_POINTS = -100;

	public static final int MAX_POINTS = 100;

	public static final ContributionRules ZERO = new ContributionRules(filled(AttendanceMark.class), 0, 0,
		filled(EventRole.class));

	public ContributionRules {
		attendance = Collections.unmodifiableMap(new EnumMap<>(attendance));
		eventRoles = Collections.unmodifiableMap(new EnumMap<>(eventRoles));
	}

	public int pointsFor(AttendanceMark mark) {
		return attendance.getOrDefault(mark, 0);
	}

	public int pointsFor(EventRole role) {
		return eventRoles.getOrDefault(role, 0);
	}

	public static boolean validPoints(int points) {
		return points >= MIN_POINTS && points <= MAX_POINTS;
	}

	private static <E extends Enum<E>> Map<E, Integer> filled(Class<E> type) {
		Map<E, Integer> values = new EnumMap<>(type);
		for (E key : type.getEnumConstants()) {
			values.put(key, 0);
		}
		return values;
	}

}
