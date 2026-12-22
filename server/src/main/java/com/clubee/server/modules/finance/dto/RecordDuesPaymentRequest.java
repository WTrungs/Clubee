package com.clubee.server.modules.finance.dto;

public record RecordDuesPaymentRequest(Long amount, String paidOn, Long version) {
}
