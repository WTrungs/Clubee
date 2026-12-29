package com.clubee.server.modules.finance.dto;

public record SettlementLineDecisionRequest(String action, String note, Long version) {
}
