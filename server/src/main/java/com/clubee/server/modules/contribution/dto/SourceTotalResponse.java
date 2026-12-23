package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.contribution.entity.ContributionSource;

public record SourceTotalResponse(ContributionSource source, long points, long count) {
}
