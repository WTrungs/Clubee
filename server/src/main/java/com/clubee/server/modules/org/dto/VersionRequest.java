package com.clubee.server.modules.org.dto;

import jakarta.validation.constraints.NotNull;

public record VersionRequest(@NotNull(message = "{validation.version.required}") Long version) {
}
