package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.entity.ContributionRules;
import java.util.LinkedHashMap;
import java.util.Map;

public record ContributionRulesResponse(Map<String, Integer> attendance, int taskDone, int taskLatePenalty,
	Map<String, Integer> eventRoles) {

	public static ContributionRulesResponse from(ContributionRules rules) {
		Map<String, Integer> attendance = new LinkedHashMap<>();
		for (AttendanceMark mark : AttendanceMark.values()) {
			attendance.put(mark.name(), rules.pointsFor(mark));
		}
		Map<String, Integer> roles = new LinkedHashMap<>();
		for (EventRole role : EventRole.values()) {
			roles.put(role.name(), rules.pointsFor(role));
		}
		return new ContributionRulesResponse(attendance, rules.taskDone(), rules.taskLatePenalty(), roles);
	}

}
