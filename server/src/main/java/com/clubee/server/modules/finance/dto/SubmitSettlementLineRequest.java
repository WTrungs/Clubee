package com.clubee.server.modules.finance.dto;

import java.util.List;

public record SubmitSettlementLineRequest(Long amount, String description, String spentOn,
	List<String> attachmentIds, Long version) {
}
