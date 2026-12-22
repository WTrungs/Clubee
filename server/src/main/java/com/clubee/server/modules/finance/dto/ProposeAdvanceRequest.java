package com.clubee.server.modules.finance.dto;

public record ProposeAdvanceRequest(String fundId, Long amount, String purpose, String category, String settleBy) {
}
