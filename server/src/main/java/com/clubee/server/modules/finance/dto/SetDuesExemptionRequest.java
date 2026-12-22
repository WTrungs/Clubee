package com.clubee.server.modules.finance.dto;

public record SetDuesExemptionRequest(String kind, Long amount, String reason, Long version) {
}
