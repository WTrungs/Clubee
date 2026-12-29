package com.clubee.server.modules.contribution.service;

import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.dto.UpdateContributionRulesRequest;
import com.clubee.server.modules.contribution.entity.ContributionRules;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

final class RuleInputs {

	static final String POINTS_KEY = "validation.contribution.points";

	private RuleInputs() {
	}

	static ContributionRules parse(UpdateContributionRulesRequest.Rules input) {
		FieldErrors errors = new FieldErrors();
		Map<String, Object> attendanceInput = input == null ? null : input.attendance();
		Map<String, Object> roleInput = input == null ? null : input.eventRoles();
		Map<AttendanceMark, Integer> attendance = new EnumMap<>(AttendanceMark.class);
		for (AttendanceMark mark : AttendanceMark.values()) {
			read(attendanceInput == null ? null : attendanceInput.get(mark.name()), "attendance." + mark.name(), errors)
				.ifPresent(points -> attendance.put(mark, points));
		}
		Optional<Integer> taskDone = read(input == null ? null : input.taskDone(), "taskDone", errors);
		Optional<Integer> taskLatePenalty = read(input == null ? null : input.taskLatePenalty(), "taskLatePenalty",
			errors);
		Map<EventRole, Integer> roles = new EnumMap<>(EventRole.class);
		for (EventRole role : EventRole.values()) {
			read(roleInput == null ? null : roleInput.get(role.name()), "eventRoles." + role.name(), errors)
				.ifPresent(points -> roles.put(role, points));
		}
		errors.throwIfAny();
		return new ContributionRules(attendance, taskDone.orElseThrow(), taskLatePenalty.orElseThrow(), roles);
	}

	static Optional<Integer> points(Object value) {
		if (value instanceof Integer points && ContributionRules.validPoints(points)) {
			return Optional.of(points);
		}
		return Optional.empty();
	}

	private static Optional<Integer> read(Object value, String field, FieldErrors errors) {
		Optional<Integer> points = points(value);
		errors.addIf(points.isEmpty(), field, POINTS_KEY);
		return points;
	}

}
