package com.clubee.server.modules.club.api;

import java.time.LocalDate;
import java.util.UUID;

public record ClubSnapshot(UUID id, String name, LocalDate foundedOn, boolean dissolved) {
}
