package com.clubee.server.modules.contribution.api;

import java.util.List;

public record ContributionTotals(long total, List<SourcePoints> bySource) {
}
