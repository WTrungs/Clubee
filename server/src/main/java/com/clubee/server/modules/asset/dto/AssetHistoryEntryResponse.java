package com.clubee.server.modules.asset.dto;

import java.time.Instant;

public record AssetHistoryEntryResponse(Instant at, AssetPersonRef by, String kind, String summary, String note) {
}
