package com.clubee.server.modules.club.dto;

import java.time.Instant;

public record ClubStatusChangeResponse(String status, Instant at, PersonRefResponse by, String reason) {
}
