package com.clubee.server.modules.roster.dto;

public record MyMembershipTransitionRequest(String action, String reason, Long version) {
}
