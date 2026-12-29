package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.contribution.api.ContributionRefType;
import java.util.UUID;

public record ContributionRefResponse(ContributionRefType type, UUID id) {
}
