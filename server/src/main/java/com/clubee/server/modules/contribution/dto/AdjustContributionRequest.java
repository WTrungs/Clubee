package com.clubee.server.modules.contribution.dto;

public record AdjustContributionRequest(String userId, Object points, String reason) {
}
