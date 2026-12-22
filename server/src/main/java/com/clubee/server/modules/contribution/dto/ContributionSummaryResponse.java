package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.report.api.ReportRange;
import java.util.List;

public record ContributionSummaryResponse(PersonRefResponse person, ReportRange range, long total,
	List<SourceTotalResponse> bySource, List<ContributionRecordResponse> records) {
}
