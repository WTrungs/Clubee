package com.clubee.server.modules.account.dto;

public record AccountTransitionRequest(String action, String reason, Long version) {
}
