package com.clubee.server.modules.roster.dto;

public record MemberTransitionRequest(String action, Long version, String reason, String departmentId) {
}
