package com.clubee.server.modules.asset.dto;

import java.util.List;

public record LoanPriorityResponse(int rank, int total, boolean enough, List<LoanBlockerResponse> blockers) {
}
