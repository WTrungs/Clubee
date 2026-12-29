package com.clubee.server.modules.finance.service;

import java.util.List;

public record AdvanceFilter(String fundId, List<String> statuses, boolean mine, boolean overdue, String q) {
}
