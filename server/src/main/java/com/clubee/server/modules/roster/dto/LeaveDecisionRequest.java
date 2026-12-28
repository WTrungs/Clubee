package com.clubee.server.modules.roster.dto;

public record LeaveDecisionRequest(String action, String note, Long version) {
}
