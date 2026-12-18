package com.clubee.server.modules.finance.dto;

import java.time.LocalDate;

public record ReportPeriodOptionResponse(String kind, String key, String label, LocalDate from, LocalDate to) {
}
