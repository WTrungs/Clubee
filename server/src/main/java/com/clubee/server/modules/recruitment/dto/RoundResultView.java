package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.entity.RoundOutcome;
import java.time.Instant;
import java.util.UUID;

public record RoundResultView(UUID roundId, String roundName, RoundOutcome result, Integer score, String note, PersonName by, Instant at,
        boolean editable) {
}
