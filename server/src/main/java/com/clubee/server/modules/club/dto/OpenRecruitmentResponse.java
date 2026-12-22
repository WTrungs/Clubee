package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.api.OpenRecruitment;
import java.time.Instant;
import java.util.List;

public record OpenRecruitmentResponse(String id, String name, Instant closesAt, List<Department> departments) {

	public record Department(String id, String name, int quota) {
	}

	public OpenRecruitmentResponse {
		departments = List.copyOf(departments);
	}

	public static OpenRecruitmentResponse from(OpenRecruitment recruitment) {
		return new OpenRecruitmentResponse(recruitment.id().toString(), recruitment.name(), recruitment.closesAt(),
			recruitment.departments().stream()
				.map(department -> new Department(department.id().toString(), department.name(), department.quota()))
				.toList());
	}

}
