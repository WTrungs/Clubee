package com.clubee.server.modules.contribution.repository;

import com.clubee.server.modules.contribution.entity.ContributionSource;
import java.util.UUID;

public record SourceTotalRow(UUID accountId, ContributionSource source, long points, long count) {
}
