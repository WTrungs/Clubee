package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.ApplicationScorecards;
import com.clubee.server.modules.recruitment.dto.ConflictDeclarationRequest;
import com.clubee.server.modules.recruitment.dto.JudgingBoard;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.ScorecardRequest;
import com.clubee.server.modules.recruitment.dto.ScorecardView;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.Scorecard;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.ScorecardRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class JudgingService {
    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final ScorecardRepository scorecards;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;
    private final RecruitmentJudging judging;
    private final ScorecardViews views;
    private final AccountDirectory accounts;
    private final RecruitmentGate gate;
    private final ClubMutationLock locks;
    private final Clock clock;

    private record Target(Recruitment recruitment, RecruitmentConfiguration configuration, RecruitmentApplication application, RecruitmentRequest.Round round) {
    }

    @Transactional(readOnly = true)
    public JudgingBoard board(UUID clubId, UUID actorId, UUID recruitmentId) {
        gate.enter(clubId, actorId);
        var recruitment = recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
        requireJudge(recruitment, actorId);
        return views.boardOf(recruitment, actorId, recruitment.statusAt(Instant.now(clock)).decided() || gate.dissolved(clubId));
    }

    @Transactional
    public ScorecardView declare(UUID clubId, UUID actorId, UUID recruitmentId, UUID applicationId, UUID roundId, ConflictDeclarationRequest request) {
        var target = enter(clubId, actorId, recruitmentId, applicationId, roundId);
        requireOpenRound(target);
        scorecards.findByApplicationIdAndRoundIdAndJudgeId(applicationId, roundId, actorId).ifPresent(card -> {
            throw new BusinessException(ErrorCode.ALREADY_DECLARED).withDetail(card.isRelated() ? "error.scorecard.declaredRelated" : "error.ALREADY_DECLARED");
        });
        ScorecardForm.relationError(request).ifPresent(error -> {
            throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.scorecard.declaration").withErrors(List.of(error));
        });
        var judge = RecruitmentViews.personIn(accounts.namesOf(List.of(actorId)), actorId);
        return ScorecardViews.of(scorecards.saveAndFlush(Scorecard.declare(target.application(), roundId, target.round().name(), judge, request.related(),
            ScorecardForm.strip(request.note()), Instant.now(clock))));
    }

    @Transactional
    public ScorecardView submit(UUID clubId, UUID actorId, UUID recruitmentId, UUID applicationId, UUID roundId, ScorecardRequest request) {
        var target = enter(clubId, actorId, recruitmentId, applicationId, roundId);
        var card = scorecards.findByApplicationIdAndRoundIdAndJudgeId(applicationId, roundId, actorId).orElse(null);
        if (card != null && card.submitted()) RecruitmentGate.requireVersion(request.version(), card.getVersion(), "error.scorecard.version");
        requireOpenRound(target);
        if (card == null) throw new BusinessException(ErrorCode.DECLARATION_REQUIRED);
        if (card.isRelated()) throw new BusinessException(ErrorCode.JUDGE_CONFLICT);
        var form = ScorecardForm.parse(ScoreRules.criteriaOf(target.configuration()), request);
        if (!form.errors().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.scorecard.validation").withErrors(form.errors());
        }
        card.submit(form.scores(), form.comment(), form.conclusion(), Instant.now(clock));
        return ScorecardViews.of(scorecards.saveAndFlush(card));
    }

    @Transactional(readOnly = true)
    public ApplicationScorecards cards(UUID clubId, UUID actorId, UUID recruitmentId, UUID applicationId) {
        gate.enter(clubId, actorId);
        var recruitment = recruitments.findByClubIdAndId(clubId, recruitmentId);
        boolean board = gate.grantsOf(clubId, actorId).contains(Permission.REC_01);
        if (!board && recruitment.filter(row -> judging.isJudge(row, actorId)).isEmpty()) {
            throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.recruitment.forbidden.scorecards");
        }
        var application = applications.findByClubIdAndRecruitmentIdAndId(clubId, recruitmentId, applicationId)
            .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        return views.cardsOf(recruitment.orElseThrow(), application.getId(), board ? null : actorId);
    }

    private Target enter(UUID clubId, UUID actorId, UUID recruitmentId, UUID applicationId, UUID roundId) {
        locks.acquire(clubId);
        gate.enter(clubId, actorId);
        gate.requireWritable(clubId);
        var recruitment = recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(JudgingService::notFound);
        requireJudge(recruitment, actorId);
        var application = applications.findByClubIdAndRecruitmentIdAndId(clubId, recruitmentId, applicationId).orElseThrow(JudgingService::notFound);
        var configuration = configurations.of(recruitment);
        var round = configuration.rounds().stream().filter(candidate -> candidate.id().equals(roundId)).findFirst().orElseThrow(JudgingService::notFound);
        return new Target(recruitment, configuration, application, round);
    }

    private void requireOpenRound(Target target) {
        if (target.recruitment().statusAt(Instant.now(clock)).decided()) {
            throw new BusinessException(ErrorCode.RECRUITMENT_FINALIZED).withDetail("error.recruitment.finalized");
        }
        var rounds = progress.of(target.application(), target.configuration());
        if (rounds.decided(target.round().id())) throw new BusinessException(ErrorCode.ROUND_DECIDED);
        if (!target.round().id().equals(rounds.currentRoundId())) throw new BusinessException(ErrorCode.NOT_IN_ROUND);
    }

    private void requireJudge(Recruitment recruitment, UUID actorId) {
        if (!judging.isJudge(recruitment, actorId)) throw new BusinessException(ErrorCode.NOT_A_JUDGE);
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.APPLICATION_NOT_FOUND).withDetail("error.round.notFound");
    }
}
