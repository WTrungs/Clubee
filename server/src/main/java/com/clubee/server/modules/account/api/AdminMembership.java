package com.clubee.server.modules.account.api;

import java.time.LocalDate;
import java.util.UUID;

public record AdminMembership(UUID clubId, String clubName, String status, LocalDate joinedOn, LocalDate leftOn) {
}
