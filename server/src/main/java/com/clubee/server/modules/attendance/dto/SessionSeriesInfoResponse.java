package com.clubee.server.modules.attendance.dto;

import java.util.UUID;

public record SessionSeriesInfoResponse(UUID id, int index, int count) {
}
