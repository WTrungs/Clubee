package com.clubee.server.modules.asset.dto;

import com.clubee.server.modules.asset.entity.LoanProgramType;
import java.time.LocalDate;
import java.util.UUID;

public record LoanProgramOptionResponse(LoanProgramType type, UUID id, String name, LocalDate startOn,
	LocalDate endOn) {
}
