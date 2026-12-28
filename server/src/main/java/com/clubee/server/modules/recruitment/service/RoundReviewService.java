package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.ApplicationDetail;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.RoundResultRequest;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.RoundResultRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RoundReviewService {
    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final RoundResultRepository results;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;
    private final AccountDirectory accounts;
    private final RecruitmentGate gate;
    private final ApplicationViews views;
    private final Clock clock;

    @Transactional
    public ApplicationDetail review(UUID clubId, UUID actorId, UUID recruitmentId, UUID applicationId, UUID roundId, RoundResultRequest request) {
        gate.write(clubId, actorId, Permission.REC_04, "error.recruitment.forbidden.review");
        var recruitment = recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(RoundReviewService::notFound);
        var application = applications.findByClubIdAndRecruitmentIdAndId(clubId, recruitmentId, applicationId).orElseThrow(RoundReviewService::notFound);
        var configuration = configurations.of(recruitment);
        var round = configuration.rounds().stream().filter(candidate -> candidate.id().equals(roundId)).findFirst().orElseThrow(RoundReviewService::notFound);
        RecruitmentGate.requireVersion(request.version(), application.getVersion(), "error.round.version");
        var now = Instant.now(clock);
        var status = recruitment.statusAt(now);
        if (status.decided()) throw new BusinessException(ErrorCode.RECRUITMENT_FINALIZED).withDetail("error.round.finalized");
        if (application.getStatus() == ApplicationStatus.WITHDRAWN) throw new BusinessException(ErrorCode.APPLICATION_WITHDRAWN);
        var rounds = progress.of(application, configuration);
        if (!rounds.decided(roundId) && !roundId.equals(rounds.currentRoundId())) throw new BusinessException(ErrorCode.ROUND_NOT_REACHED);
        if (rounds.decided(roundId) && !rounds.editable(roundId, status)) throw new BusinessException(ErrorCode.ROUND_LOCKED);
        var decision = RoundDecision.parse(request);
        if (!decision.errors().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.round.validation").withErrors(decision.errors());
        }
        save(rounds, round, decision, actorId, now);
        application.reviewed(decision.outcome());
        applications.saveAndFlush(application);
        return views.detail(recruitment, application, actorId);
    }

    private void save(ApplicationProgress rounds, RecruitmentRequest.Round round, RoundDecision decision, UUID actorId, Instant now) {
        var reviewer = RecruitmentViews.personIn(accounts.namesOf(List.of(actorId)), actorId);
        var result = rounds.decided(round.id()) ? rounds.results().get(round.id()) : RoundResult.of(rounds.application(), round.id(), round.name());
        results.saveAndFlush(result.decide(decision.outcome(), decision.score(), decision.note(), reviewer, now));
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.APPLICATION_NOT_FOUND).withDetail("error.round.notFound");
    }
}
