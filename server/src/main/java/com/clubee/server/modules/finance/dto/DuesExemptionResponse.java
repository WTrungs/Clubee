package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import java.time.Instant;

public record DuesExemptionResponse(DuesExemptionKind kind, String reason, PersonRefResponse by, Instant at) {
}
