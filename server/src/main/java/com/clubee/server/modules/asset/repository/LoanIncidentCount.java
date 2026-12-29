package com.clubee.server.modules.asset.repository;

import java.util.UUID;

public record LoanIncidentCount(UUID loanId, Long count) {
}
