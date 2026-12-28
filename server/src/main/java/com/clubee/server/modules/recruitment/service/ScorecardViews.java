package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.dto.ApplicationScorecards;
import com.clubee.server.modules.recruitment.dto.JudgingBoard;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.ScorecardView;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.Scorecard;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.ScorecardRepository;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ScorecardViews {
    private final RecruitmentApplicationRepository applications;
    private final ScorecardRepository scorecards;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;

    JudgingBoard boardOf(Recruitment recruitment, UUID judgeId, boolean locked) {
        var configuration = configurations.of(recruitment);
        var rounds = configuration.rounds();
        var roundIds = rounds.stream().map(RecruitmentRequest.Round::id).toList();
        var mine = scorecards.findByRecruitmentIdAndJudgeId(recruitment.getId(), judgeId).stream()
            .collect(Collectors.toMap(card -> new Place(card.getApplicationId(), card.getRoundId()), Function.identity()));
        var rows = applications.findByClubIdAndRecruitmentIdOrderBySubmittedAtAscIdAsc(recruitment.getClubId(), recruitment.getId());
        var waiting = progress.of(rows, configuration).stream().filter(application -> application.currentRoundId() != null)
            .sorted(Comparator.comparing((ApplicationProgress application) -> roundIds.indexOf(application.currentRoundId())).reversed()
                .thenComparing(application -> application.application().getApplicantName(), Collator.getInstance(Locale.of("vi"))))
            .map(application -> rowOf(application, configuration,
                mine.get(new Place(application.application().getId(), application.currentRoundId())), locked)).toList();
        return new JudgingBoard(ScoreRules.criteriaOf(configuration), waiting);
    }

    ApplicationScorecards cardsOf(Recruitment recruitment, UUID applicationId, UUID onlyJudgeId) {
        var configuration = configurations.of(recruitment);
        var byRound = scorecards.findByRecruitmentIdAndApplicationId(recruitment.getId(), applicationId).stream()
            .filter(card -> onlyJudgeId == null || card.getJudgeId().equals(onlyJudgeId))
            .sorted(Comparator.comparing(Scorecard::getJudgeName, Collator.getInstance(Locale.of("vi")))).collect(Collectors.groupingBy(Scorecard::getRoundId));
        return new ApplicationScorecards(ScoreRules.criteriaOf(configuration), configuration.rounds().stream().filter(round -> byRound.containsKey(round.id()))
            .map(round -> new ApplicationScorecards.Round(round.id(), round.name(), onlyJudgeId == null ? ScoreRules.averageOf(byRound.get(round.id())) : null,
                byRound.get(round.id()).stream().map(ScorecardViews::of).toList())).toList());
    }

    static ScorecardView of(Scorecard card) {
        return new ScorecardView(card.getId(), new PersonName(card.getJudgeId(), card.getJudgeName()), card.getRoundId(), card.getRoundName(),
            card.isRelated(), card.getRelationNote(), card.getScores(), ScoreRules.percentOf(card), card.getComment(), card.getConclusion(),
            card.getSubmittedAt(), card.getVersion());
    }

    private static JudgingBoard.Row rowOf(ApplicationProgress progress, RecruitmentConfiguration configuration, Scorecard card, boolean locked) {
        var application = progress.application();
        var round = configuration.rounds().stream().filter(candidate -> candidate.id().equals(progress.currentRoundId())).findFirst().orElseThrow();
        return new JudgingBoard.Row(new JudgingBoard.Candidate(application.getId(), new PersonName(application.getAccountId(), application.getApplicantName()),
            application.getChoices(), MyApplicationViews.answersOf(application, configuration)), round.id(), round.name(),
            card == null ? null : card.isRelated(), card == null ? null : of(card), actionsOf(card, locked));
    }

    private static List<String> actionsOf(Scorecard card, boolean locked) {
        if (locked) return List.of();
        if (card == null) return List.of("DECLARE");
        return card.isRelated() ? List.of() : List.of("SCORE");
    }

    private record Place(UUID applicationId, UUID roundId) {
    }
}
