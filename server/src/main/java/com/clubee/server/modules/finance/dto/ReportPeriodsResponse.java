package com.clubee.server.modules.finance.dto;

import java.util.List;

public record ReportPeriodsResponse(List<ReportPeriodOptionResponse> months,
	List<ReportPeriodOptionResponse> semesters, List<ReportPeriodOptionResponse> terms) {
}
