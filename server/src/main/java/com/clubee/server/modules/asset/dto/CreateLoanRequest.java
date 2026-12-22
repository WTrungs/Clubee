package com.clubee.server.modules.asset.dto;

import java.time.LocalDate;

public record CreateLoanRequest(Integer quantity, String purpose, LocalDate borrowOn, LocalDate dueOn) {

	public CreateLoanRequest {
		purpose = purpose == null ? "" : purpose.strip();
	}

}
