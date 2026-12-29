package com.clubee.server.modules.account.api;

import java.time.LocalDate;
import java.util.UUID;

public record AdminClubView(UUID id, String name, String shortName, String field, String status, String logoUrl,
		LocalDate foundedOn, long memberCount) {
}
