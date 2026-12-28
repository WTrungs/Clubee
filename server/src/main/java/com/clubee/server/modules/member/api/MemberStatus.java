package com.clubee.server.modules.member.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum MemberStatus {

	PENDING("Chờ duyệt"),
	PROBATION("Thử việc"),
	ACTIVE("Chính thức"),
	ON_LEAVE("Tạm nghỉ"),
	LEFT("Đã rời");

	public static final Set<MemberStatus> ROSTER = Collections.unmodifiableSet(EnumSet.of(PROBATION, ACTIVE, ON_LEAVE));

	public static final Set<MemberStatus> WORKING = Collections.unmodifiableSet(EnumSet.of(PROBATION, ACTIVE));

	private final String label;

	MemberStatus(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public boolean onRoster() {
		return ROSTER.contains(this);
	}

}
