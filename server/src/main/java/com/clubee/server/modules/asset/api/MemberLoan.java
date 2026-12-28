package com.clubee.server.modules.asset.api;

import java.time.LocalDate;
import java.util.UUID;

public record MemberLoan(UUID id, String assetName, int quantity, LocalDate dueOn, boolean onLoan, boolean overdue) {

	public String title() {
		return quantity + " " + assetName;
	}

}
