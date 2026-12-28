package com.clubee.server.modules.recruitment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EarlyClosureRequest(@NotNull(message = "{validation.recruitment.field}") @Pattern(regexp = "EARLY_CLOSE", message = "{validation.recruitment.field}") String action,
        @NotNull(message = "{validation.recruitment.field}") Long version, @NotBlank(message = "{validation.recruitment.field}") @Size(min = 5, max = 500, message = "{validation.recruitment.field}") String reason) {
    public EarlyClosureRequest(Long version, String reason) { this("EARLY_CLOSE", version, reason); }
    public EarlyClosureRequest { reason = reason == null ? null : reason.trim(); }
}
