package com.clubee.server.modules.org.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum PositionRole {

	PRESIDENT("Chủ nhiệm"),
	VICE_PRESIDENT("Phó chủ nhiệm"),
	TREASURER("Thủ quỹ"),
	DEPARTMENT_HEAD("Trưởng ban"),
	DEPARTMENT_VICE_HEAD("Phó ban"),
	EVENT_LEAD("Trưởng BTC"),
	SUBCOMMITTEE_LEAD("Trưởng tiểu ban"),
	JUDGE("Giám khảo"),
	CUSTOM("Chức vụ khác"),
	EVENT_CUSTOM("Chức vụ sự kiện khác");

	public static final Set<PositionRole> BOARD = Collections.unmodifiableSet(
		EnumSet.of(PRESIDENT, VICE_PRESIDENT, TREASURER));

	public static final Set<PositionRole> STANDING = Collections.unmodifiableSet(
		EnumSet.of(PRESIDENT, VICE_PRESIDENT, TREASURER, DEPARTMENT_HEAD, DEPARTMENT_VICE_HEAD, CUSTOM));

	public static final Set<PositionRole> PRESIDENCY = Collections.unmodifiableSet(
		EnumSet.of(PRESIDENT, VICE_PRESIDENT));

	private final String title;

	PositionRole(String title) {
		this.title = title;
	}

	public String title() {
		return title;
	}

	public boolean isStanding() {
		return STANDING.contains(this);
	}

}
