package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.report.api.ReportRange;
import java.util.List;

public record ContributionMemberPageResponse(List<ContributionMemberRowResponse> content, int page, int size,
	long totalElements, int totalPages, ReportRange range) {
}
