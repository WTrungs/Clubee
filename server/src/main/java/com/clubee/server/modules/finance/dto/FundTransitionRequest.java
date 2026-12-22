package com.clubee.server.modules.finance.dto;

import java.util.List;
import java.util.Map;

public record FundTransitionRequest(String action, Long version, List<Map<String, Object>> shares) {
}
