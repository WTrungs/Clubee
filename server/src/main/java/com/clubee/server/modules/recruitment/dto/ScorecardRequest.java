package com.clubee.server.modules.recruitment.dto;

import java.math.BigDecimal;
import java.util.List;

public record ScorecardRequest(List<Score> scores, String comment, String conclusion, Long version) {
    @Override
    public String toString() {
        return "ScorecardRequest[]";
    }

    public record Score(String criterionId, BigDecimal score) {
    }
}
