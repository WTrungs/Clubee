package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.recruitment.dto.ApplicantHistory;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ApplicantRecords {
    private final RecruitmentApplicationRepository applications;
    private final RecruitmentRepository recruitments;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;
    private final MembershipRecords memberships;

    Map<UUID, ApplicantRecord> of(UUID clubId, List<RecruitmentApplication> current) {
        if (current.isEmpty()) return Map.of();
        var people = current.stream().map(RecruitmentApplication::getAccountId).distinct().toList();
        var submitted = applications.findByClubIdAndAccountIdInOrderBySubmittedAtDescIdDesc(clubId, people).stream()
            .collect(Collectors.groupingBy(RecruitmentApplication::getAccountId));
        var stays = memberships.findByPeople(clubId, people).stream().collect(Collectors.groupingBy(MembershipRecord::accountId));
        return current.stream().collect(Collectors.toMap(RecruitmentApplication::getId, application -> ApplicantRecord.of(application,
            submitted.getOrDefault(application.getAccountId(), List.of()), stays.getOrDefault(application.getAccountId(), List.of()))));
    }

    ApplicantHistory historyOf(ApplicantRecord record) {
        var rows = recruitments.findByIdIn(record.applications().stream().map(RecruitmentApplication::getRecruitmentId).toList()).stream()
            .collect(Collectors.toMap(Recruitment::getId, Function.identity()));
        return new ApplicantHistory(record.applications().stream().map(prior -> priorOf(prior, rows.get(prior.getRecruitmentId()))).toList(),
            record.priorMemberships());
    }

    private ApplicantHistory.PriorApplication priorOf(RecruitmentApplication application, Recruitment recruitment) {
        var rounds = progress.of(application, configurations.of(recruitment));
        var results = rounds.orderedResults();
        return new ApplicantHistory.PriorApplication(application.getId(), new ApplicantHistory.RecruitmentRef(recruitment.getId(), recruitment.getName()),
            application.getSubmittedAt(), application.getStatus(),
            results.stream().map(result -> new ApplicantHistory.PriorRoundResult(result.getRoundName(), result.getOutcome(), result.getScore(), result.getNote())).toList(),
            rounds.totalScore(), results.stream().filter(result -> !result.passed()).findFirst().map(RoundResult::getNote).orElse(null),
            ApplicationOutcomes.of(application));
    }
}
