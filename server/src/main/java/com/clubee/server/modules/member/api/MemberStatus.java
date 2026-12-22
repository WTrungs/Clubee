package com.clubee.server.modules.member.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum MemberStatus {

	PENDING, PROBATION, ACTIVE, ON_LEAVE, LEFT;

	public static final Set<MemberStatus> ROSTER = Collections.unmodifiableSet(EnumSet.of(PROBATION, ACTIVE, ON_LEAVE));

	public static final Set<MemberStatus> WORKING = Collections.unmodifiableSet(EnumSet.of(PROBATION, ACTIVE));

	public boolean onRoster() {
		return ROSTER.contains(this);
	}

}
