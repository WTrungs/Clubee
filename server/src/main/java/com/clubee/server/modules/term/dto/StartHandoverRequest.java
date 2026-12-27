package com.clubee.server.modules.term.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StartHandoverRequest(
    @NotNull(message = "{validation.handover.term}") UUID fromTermId,
    @NotNull(message = "{validation.handover.term}") UUID toTermId) {
}
