package com.clubee.server.modules.roster.dto;

import java.util.UUID;

public record ResignBlockerResponse(Kind kind, UUID refId, UUID clubId, String title) {

	public enum Kind {
		POSITION, TASK, TASK_REVIEW, ADVANCE, ASSET_LOAN, APPOINTMENT
	}

}
