package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.recruitment.api.RecruitmentProvisioning;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.CriterionScore;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import com.clubee.server.modules.recruitment.entity.InterviewBooking;
import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.entity.RoundOutcome;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import com.clubee.server.modules.recruitment.entity.SavedAnswer;
import com.clubee.server.modules.recruitment.entity.Scorecard;
import com.clubee.server.modules.recruitment.entity.ScorecardConclusion;
import com.clubee.server.modules.recruitment.repository.InterviewBookingRepository;
import com.clubee.server.modules.recruitment.repository.InterviewSlotRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.RoundResultRepository;
import com.clubee.server.modules.recruitment.repository.ScorecardRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class RecruitmentProvisioningService implements RecruitmentProvisioning {
    private final RecruitmentRepository recruitments;
    private final RecruitmentJudgeRepository judges;
    private final RecruitmentApplicationRepository applications;
    private final RoundResultRepository results;
    private final InterviewSlotRepository slots;
    private final InterviewBookingRepository bookings;
    private final ScorecardRepository scorecards;
    private final RecruitmentConfigurations configurations;
    private final RecruitmentDepartments departments;
    private final OrgProvisioning org;
    private final AccountDirectory accounts;

    private record Target(RecruitmentSeed seed, Recruitment recruitment, RecruitmentConfiguration configuration, List<InterviewSlot> slots, Map<UUID, String> departments) {
    }

    @Override
    @Transactional
    public boolean createIfMissing(RecruitmentSeed seed) {
        if (recruitments.existsByClubIdAndName(seed.clubId(), seed.name())) return false;
        var configuration = configurationOf(seed);
        var recruitment = recruitments.saveAndFlush(Recruitment.create(seed.clubId(), seed.createdBy(), seed.name(), seed.description(), seed.opensAt(),
            seed.closesAt(), configurations.write(configuration)));
        for (var judge : seed.judges()) {
            judges.saveAndFlush(RecruitmentJudge.assign(seed.clubId(), recruitment.getId(), judge, seed.createdBy()));
            org.assignJudgeIfMissing(seed.clubId(), judge, recruitment.getId(), DateText.dayOf(seed.createdAt()), seed.createdBy());
        }
        var opened = seed.slots().stream().map(slot -> slots.saveAndFlush(InterviewSlot.create(recruitment, roundOf(configuration, slot.round()).id(), seed.createdBy())
            .arrange(slot.startsAt(), slot.endsAt(), slot.location(), slot.capacity(), slot.judges().stream().map(this::person).toList()))).toList();
        var target = new Target(seed, recruitment, configuration, opened, departments.namesOf(seed.clubId()));
        seed.applications().forEach(application -> add(target, application));
        finish(target);
        recruitments.backdate(recruitment.getId(), seed.createdAt());
        return true;
    }

    private void add(Target target, RecruitmentSeed.Application seed) {
        var configuration = target.configuration();
        var answers = IntStream.range(0, seed.answers().size()).mapToObj(index -> new SavedAnswer(configuration.questions().get(index).id(), seed.answers().get(index))).toList();
        var application = applications.saveAndFlush(RecruitmentApplication.submit(target.recruitment(), seed.accountId(), person(seed.accountId()).fullName(),
            seed.choices().stream().map(id -> new DepartmentChoice(id, target.departments().get(id))).toList(), answers, seed.submittedAt()));
        var reviewer = person(target.seed().createdBy());
        for (int index = 0; index < seed.reviews().size(); index++) {
            var review = seed.reviews().get(index);
            var round = roundOf(configuration, index);
            var outcome = review.score() == null ? RoundOutcome.FAIL : RoundOutcome.PASS;
            results.saveAndFlush(RoundResult.of(application, round.id(), round.name()).decide(outcome, review.score(), review.note(), reviewer, review.at()));
            application.reviewed(outcome);
        }
        if (seed.booking() != null) bookings.saveAndFlush(InterviewBooking.of(target.slots().get(seed.booking().slot()), application.getId(), seed.booking().at()));
        seed.cards().forEach(card -> scorecards.saveAndFlush(cardOf(configuration, application, card)));
        if (seed.outcome() != null) decide(target, application, seed.outcome());
        applications.saveAndFlush(application);
    }

    private Scorecard cardOf(RecruitmentConfiguration configuration, RecruitmentApplication application, RecruitmentSeed.Card seed) {
        var round = roundOf(configuration, seed.round());
        var card = Scorecard.declare(application, round.id(), round.name(), person(seed.judgeId()), !seed.relationNote().isBlank(), seed.relationNote(), seed.at());
        if (!seed.scores().isEmpty()) {
            var criteria = ScoreRules.criteriaOf(configuration);
            card.submit(IntStream.range(0, criteria.size()).mapToObj(index -> new CriterionScore(criteria.get(index).id(), criteria.get(index).name(),
                seed.scores().get(index), criteria.get(index).maxScore())).toList(), seed.comment(), ScorecardConclusion.PASS, seed.at());
        }
        return card;
    }

    private static void decide(Target target, RecruitmentApplication application, RecruitmentSeed.Outcome outcome) {
        var department = target.departments().get(outcome.departmentId());
        var respondBy = respondBy(target.seed().result());
        switch (outcome.decision()) {
            case ADMITTED -> application.admit(outcome.departmentId(), department, respondBy);
            case DECLINED -> {
                application.admit(outcome.departmentId(), department, respondBy);
                application.decline();
            }
            case RESERVE -> application.reserve(outcome.departmentId(), department, outcome.reserveOrder());
            case NOT_ADMITTED -> application.refuse();
        }
    }

    private void finish(Target target) {
        var result = target.seed().result();
        if (result == null) return;
        target.recruitment().finalizeResults(result.finalizedAt(), result.responseDays());
        if (result.closedAt() != null) target.recruitment().close(result.closedAt(), result.closeReason());
        recruitments.saveAndFlush(target.recruitment());
    }

    private static Instant respondBy(RecruitmentSeed.Result result) {
        return result.finalizedAt().plus(Duration.ofDays(result.responseDays()));
    }

    private static RecruitmentRequest.Round roundOf(RecruitmentConfiguration configuration, int index) {
        return configuration.rounds().get(index);
    }

    private static RecruitmentConfiguration configurationOf(RecruitmentSeed seed) {
        return new RecruitmentConfiguration(seed.quotas().stream().map(quota -> new RecruitmentRequest.Quota(quota.departmentId(), quota.quota())).toList(),
            seed.rounds().stream().map(name -> new RecruitmentRequest.Round(UUID.randomUUID(), name)).toList(),
            seed.questions().stream().map(question -> new RecruitmentRequest.Question(UUID.randomUUID(), question.text(), question.required())).toList(),
            seed.criteria().stream().map(criterion -> new RecruitmentRequest.Criterion(UUID.randomUUID(), criterion.name(), criterion.maxScore())).toList());
    }

    private PersonName person(UUID accountId) {
        return RecruitmentViews.personIn(accounts.namesOf(List.of(accountId)), accountId);
    }
}
