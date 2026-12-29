package com.clubee.server.modules.event.api;

public record EventAttention(int approvals, int coHostInvites) {

	public static final EventAttention NONE = new EventAttention(0, 0);

}
