package com.clubee.server.modules.event.api;

import java.util.List;
import java.util.UUID;

public record EventReportSource(Registrations registrations, List<Subcommittee> subcommittees,
	List<CrewMember> crew) {

	public record Registrations(Integer capacity, long confirmed, long waitlisted, long reconfirmPending,
		long cancelled, long guests) {
	}

	public record Subcommittee(UUID id, String name) {
	}

	public record CrewMember(UUID accountId, String subcommitteeName, String role) {
	}

}
