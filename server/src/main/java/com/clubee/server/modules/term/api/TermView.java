package com.clubee.server.modules.term.api;

import java.time.LocalDate;
import java.util.UUID;

public record TermView(UUID id, UUID clubId, String name, LocalDate startOn, LocalDate endOn, TermStatus status) {
}
