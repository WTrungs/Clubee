package com.clubee.server.modules.attendance.dto;

import java.util.List;
import java.util.UUID;

public record CreateSessionSeriesResponse(UUID seriesId, List<SessionSummaryResponse> sessions) {
}
