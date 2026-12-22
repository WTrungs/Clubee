package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.report.api.ReportRange;
import java.util.List;

public record LeaderboardResponse(ReportRange range, List<LeaderboardRowResponse> rows, LeaderboardRowResponse me) {
}
