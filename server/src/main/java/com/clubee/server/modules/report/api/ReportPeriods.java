package com.clubee.server.modules.report.api;

import java.util.List;

public record ReportPeriods(List<ReportPeriodOption> months, List<ReportPeriodOption> semesters,
	List<ReportPeriodOption> terms) {
}
