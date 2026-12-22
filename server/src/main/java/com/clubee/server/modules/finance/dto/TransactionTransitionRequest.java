package com.clubee.server.modules.finance.dto;

import java.util.List;

public record TransactionTransitionRequest(String action, Long version, String reason, Long actualAmount,
	String spentOn, List<String> receiptIds, String note) {
}
