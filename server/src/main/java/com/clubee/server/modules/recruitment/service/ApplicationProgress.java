package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.RoundStat;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import com.clubee.server.modules.recruitment.entity.RoundState;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

record ApplicationProgress(RecruitmentApplication application, List<RecruitmentRequest.Round> rounds, Map<UUID, RoundResult> results) {
    static ApplicationProgress of(RecruitmentApplication application, List<RecruitmentRequest.Round> rounds, Collection<RoundResult> results) {
        return new ApplicationProgress(application, rounds, results.stream().collect(Collectors.toMap(RoundResult::getRoundId, Function.identity())));
    }

    UUID currentRoundId() {
        if (application.getStatus() != ApplicationStatus.SUBMITTED) return null;
        for (var round : rounds) {
            var result = results.get(round.id());
            if (result == null) return round.id();
            if (!result.passed()) return null;
        }
        return null;
    }

    boolean passedAll() {
        return rounds.stream().map(round -> results.get(round.id())).allMatch(result -> result != null && result.passed());
    }

    int totalScore() {
        return results.values().stream().filter(RoundResult::passed).mapToInt(RoundResult::getScore).sum();
    }

    List<RoundResult> orderedResults() {
        return rounds.stream().map(round -> results.get(round.id())).filter(Objects::nonNull).toList();
    }

    boolean decided(UUID roundId) {
        return results.containsKey(roundId);
    }

    boolean editable(UUID roundId, RecruitmentStatus status) {
        if (status.decided() || application.getStatus() == ApplicationStatus.WITHDRAWN) return false;
        int next = roundIds().indexOf(roundId) + 1;
        return next >= rounds.size() || !decided(rounds.get(next).id());
    }

    boolean matches(UUID roundId, RoundState state) {
        var result = results.get(roundId);
        boolean pending = roundId.equals(currentRoundId());
        if (state == null) return pending || result != null;
        return switch (state) {
            case PENDING -> pending;
            case PASSED -> result != null && result.passed();
            case FAILED -> result != null && !result.passed();
        };
    }

    static List<RoundStat> statsOf(List<RecruitmentRequest.Round> rounds, Collection<ApplicationProgress> applications) {
        return rounds.stream().map(round -> new RoundStat(round.id(), countAt(applications, round.id(), RoundState.PENDING),
            countAt(applications, round.id(), RoundState.PASSED), countAt(applications, round.id(), RoundState.FAILED))).toList();
    }

    private static long countAt(Collection<ApplicationProgress> applications, UUID roundId, RoundState state) {
        return applications.stream().filter(progress -> progress.matches(roundId, state)).count();
    }

    private List<UUID> roundIds() {
        return rounds.stream().map(RecruitmentRequest.Round::id).toList();
    }
}
