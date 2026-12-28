package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.UUID;

public record StandingPosition(
	UUID id,
	UUID accountId,
	PositionRole role,
	String title,
	UUID departmentId,
	LocalDate startOn,
	boolean effective) {
}
