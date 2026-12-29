package com.clubee.server.modules.finance.dto;

import java.util.List;

public record CreateTransactionRequest(String fundId, String type, Long amount, String category, String description,
	String occurredOn, List<String> attachmentIds, String originalTransactionId, String direction) {
}
