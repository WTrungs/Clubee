package com.clubee.server.modules.report.api;

import java.time.LocalDate;

public record ReportPeriodOption(String kind, String key, String label, LocalDate from, LocalDate to) {
}
