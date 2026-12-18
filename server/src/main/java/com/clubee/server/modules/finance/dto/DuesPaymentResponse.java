package com.clubee.server.modules.finance.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DuesPaymentResponse(UUID id, long amount, LocalDate paidOn, PersonRefResponse confirmedBy,
	Instant confirmedAt, UUID transactionId) {
}
