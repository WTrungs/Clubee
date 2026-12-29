package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.entity.CriterionScore;
import com.clubee.server.modules.recruitment.entity.ScorecardConclusion;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ScorecardView(UUID id, PersonName judge, UUID roundId, String roundName, boolean related, String relationNote,
        List<CriterionScore> scores, Integer percent, String comment, ScorecardConclusion conclusion, Instant submittedAt, long version) {
    @Override
    public String toString() {
        return "ScorecardView[id=" + id + "]";
    }
}
