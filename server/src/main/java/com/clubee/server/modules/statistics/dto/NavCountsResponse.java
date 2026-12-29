package com.clubee.server.modules.statistics.dto;

import java.util.List;
import java.util.UUID;

public record NavCountsResponse(Items items, List<ClubTotal> clubs, Detail detail) {

	public record Items(int members, int events, int sessions, int tasks, int assets, int finance, int recruitments,
		int terms, int myTasks) {
	}

	public record ClubTotal(UUID clubId, int total) {
	}

	public record Detail(int joinRequests, int leaveRequests, int backlog, int eventApprovals, int coHostInvites,
		int loans, int generalFund, int eventFunds) {
	}

}
