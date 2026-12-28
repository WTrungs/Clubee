package com.clubee.server.modules.statistics.service;

import com.clubee.server.modules.event.api.EventAttention;
import com.clubee.server.modules.finance.api.FinanceAttention;
import com.clubee.server.modules.roster.api.RosterAttention;
import com.clubee.server.modules.statistics.dto.NavCountsResponse;

record ClubNavCounts(RosterAttention roster, EventAttention events, int sessions, int tasks, int loans,
	FinanceAttention finance, int applications, int handoverItems) {

	static final ClubNavCounts NONE = new ClubNavCounts(RosterAttention.NONE, EventAttention.NONE, 0, 0, 0,
		FinanceAttention.NONE, 0, 0);

	int total() {
		return members() + eventItems() + sessions + tasks + loans + financeItems() + applications + handoverItems;
	}

	NavCountsResponse.Items items(int myTasks) {
		return new NavCountsResponse.Items(members(), eventItems(), sessions, tasks, loans, financeItems(),
			applications, handoverItems, myTasks);
	}

	NavCountsResponse.Detail detail() {
		return new NavCountsResponse.Detail(roster.joinRequests(), roster.leaveRequests(), roster.backlog(),
			events.approvals(), events.coHostInvites(), loans, finance.generalFund(), finance.eventFunds());
	}

	private int members() {
		return roster.joinRequests() + roster.leaveRequests() + roster.backlog();
	}

	private int eventItems() {
		return events.approvals() + events.coHostInvites();
	}

	private int financeItems() {
		return finance.generalFund() + finance.eventFunds();
	}

}
