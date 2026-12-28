package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import java.util.List;
import java.util.UUID;

public record JudgingBoard(List<ScoreCriterion> criteria, List<Row> rows) {
    public record Row(Candidate application, UUID roundId, String roundName, Boolean related, ScorecardView myScorecard, List<String> allowedActions) {
    }

    public record Candidate(UUID id, PersonName applicant, List<DepartmentChoice> choices, List<ApplicationAnswer> answers) {
        @Override
        public String toString() {
            return "Candidate[id=" + id + "]";
        }
    }
}
