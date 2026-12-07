package com.clubee.server.modules.club.dto;

import java.time.LocalDate;

public record TermSummaryResponse(String id, String name, LocalDate startOn, LocalDate endOn, String status) {
}
