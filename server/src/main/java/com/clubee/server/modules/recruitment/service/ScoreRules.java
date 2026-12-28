package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.ScoreCriterion;
import com.clubee.server.modules.recruitment.entity.CriterionScore;
import com.clubee.server.modules.recruitment.entity.Scorecard;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

final class ScoreRules {
    static final ScoreCriterion GENERAL = new ScoreCriterion("general", "Đánh giá chung", 100);

    private ScoreRules() {
    }

    static List<ScoreCriterion> criteriaOf(RecruitmentConfiguration configuration) {
        if (configuration.criteria() == null || configuration.criteria().isEmpty()) return List.of(GENERAL);
        return configuration.criteria().stream()
            .map(criterion -> new ScoreCriterion(criterion.id().toString(), criterion.name(), criterion.maxScore())).toList();
    }

    static Integer percentOf(Scorecard card) {
        if (!card.submitted()) return null;
        long max = card.getScores().stream().mapToLong(CriterionScore::maxScore).sum();
        long sum = card.getScores().stream().mapToLong(CriterionScore::score).sum();
        return max == 0 ? null : roundedShare(sum * 100, max);
    }

    static Integer averageOf(Collection<Scorecard> cards) {
        var percents = cards.stream().filter(card -> !card.isRelated()).map(ScoreRules::percentOf).filter(Objects::nonNull).toList();
        return percents.isEmpty() ? null : roundedShare(percents.stream().mapToLong(Integer::longValue).sum(), percents.size());
    }

    private static int roundedShare(long total, long parts) {
        return (int) ((2 * total + parts) / (2 * parts));
    }
}
