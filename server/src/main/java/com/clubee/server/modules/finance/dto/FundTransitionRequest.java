package com.clubee.server.modules.finance.dto;

import tools.jackson.databind.JsonNode;

public record FundTransitionRequest(String action, Long version, JsonNode shares) {
}
