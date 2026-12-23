package com.clubee.server.modules.club.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OpenRecruitment(UUID id, UUID clubId, String name, Instant closesAt, List<Department> departments)
	implements OpenActivity {

	public record Department(UUID id, String name, int quota) {
	}

	public OpenRecruitment {
		departments = List.copyOf(departments);
	}

	@Override
	public Instant deadline() {
		return closesAt;
	}

}
