package com.clubee.server.modules.finance.dto;

public record UpdateDuesCampaignRequest(String name, String dueOn, Long amount, Long version) {
}
