package com.clubee.server.modules.asset.dto;

import com.clubee.server.modules.asset.entity.LoanProgramType;
import java.util.UUID;

public record LoanProgramResponse(LoanProgramType type, UUID id, String name) {
}
