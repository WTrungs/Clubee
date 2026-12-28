package com.clubee.server.modules.org.api;

import java.util.UUID;

public record PositionInfo(
	UUID id,
	PositionRole role,
	String title,
	String departmentName,
	boolean departmentClosed,
	boolean termEnded,
	UUID scopeId) {

	public boolean standing() {
		return role.isStanding();
	}

}
