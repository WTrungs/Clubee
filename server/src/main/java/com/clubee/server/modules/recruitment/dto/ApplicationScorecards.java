package com.clubee.server.modules.recruitment.dto;

import java.util.List;
import java.util.UUID;

public record ApplicationScorecards(List<ScoreCriterion> criteria, List<Round> rounds) {
    public record Round(UUID roundId, String roundName, Integer average, List<ScorecardView> cards) {
    }
}
