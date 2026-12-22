package com.clubee.server.modules.finance.api;

import java.time.LocalDate;
import java.util.UUID;

public record PersonalDues(UUID campaignId, String name, LocalDate dueOn, long amountDue, long paid, String status) {
}
