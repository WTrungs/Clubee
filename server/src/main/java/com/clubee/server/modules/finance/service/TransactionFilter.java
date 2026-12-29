package com.clubee.server.modules.finance.service;

import java.util.List;

public record TransactionFilter(String fundId, List<String> statuses, List<String> types, String category,
	String from, String to, String q, boolean mine) {
}
