package com.clubee.server.modules.roster.api;

public record RosterAttention(int joinRequests, int leaveRequests, int backlog) {

	public static final RosterAttention NONE = new RosterAttention(0, 0, 0);

}
