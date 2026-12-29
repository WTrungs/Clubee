package com.clubee.server.modules.asset.dto;

import java.time.LocalDate;
import java.util.UUID;

public record LoanBlockerResponse(UUID id, AssetPersonRef borrower, int quantity, LocalDate borrowOn, LocalDate dueOn,
	String status, LoanProgramResponse program) {
}
