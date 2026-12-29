package com.clubee.server.modules.report.api;

import java.time.LocalDate;

public record ReportRange(String label, LocalDate from, LocalDate to) {
}
