package com.clubee.server.modules.contribution.api;

import java.util.UUID;

public record ActivityRef(UUID clubId, ContributionRefType type, UUID id, String name) {
}
