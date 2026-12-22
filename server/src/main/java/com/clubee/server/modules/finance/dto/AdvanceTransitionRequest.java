package com.clubee.server.modules.finance.dto;

public record AdvanceTransitionRequest(String action, Long version, String reason, String disbursedOn) {
}
