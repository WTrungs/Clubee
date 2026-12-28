package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentResponse;
import com.clubee.server.modules.recruitment.dto.RecruitmentSummary;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentViews {
    static final String UNKNOWN_PERSON = "Không xác định";

    private final RecruitmentConfigurations configurations;
    private final RecruitmentDepartments departments;
    private final RecruitmentGate gate;
    private final RecruitmentJudgeRepository judges;
    private final RecruitmentApplicationRepository applications;
    private final ApplicationProgressReader progress;
    private final RecruitmentJudging judging;
    private final AccountDirectory accounts;
    private final Clock clock;

    List<RecruitmentSummary> summaries(UUID clubId, UUID viewerId, List<Recruitment> rows) {
        var grants = gate.grantsOf(clubId, viewerId);
        var tallies = talliesOf(rows);
        return rows.stream().map(row -> {
            var configuration = configurations.of(row);
            var status = row.statusAt(Instant.now(clock));
            var tally = tallies.getOrDefault(row.getId(), ApplicationTally.EMPTY);
            return new RecruitmentSummary(row.getId(), row.getName(), row.getOpensAt(), row.getClosesAt(), status,
                quotaTotal(configuration.quotas()), configuration.rounds().size(), tally.live(), actionCount(status, grants, tally));
        }).toList();
    }

    RecruitmentResponse detail(Recruitment row, UUID viewerId) {
        var now = Instant.now(clock);
        var status = row.statusAt(now);
        var configuration = configurations.of(row);
        var grants = gate.grantsOf(row.getClubId(), viewerId);
        var tally = talliesOf(List.of(row)).getOrDefault(row.getId(), ApplicationTally.EMPTY);
        var quotas = departments.quotasOf(row.getClubId(), configuration);
        var visible = grants.contains(Permission.REC_01) ? applicationsOf(row) : List.<RecruitmentApplication>of();
        var people = activeJudges(row).stream().map(RecruitmentJudge::getAccountId).toList();
        var names = accounts.namesOf(people);
        return new RecruitmentResponse(row.getId(), row.getName(), row.getOpensAt(), row.getClosesAt(), status,
            quotaTotal(configuration.quotas()), configuration.rounds().size(), tally.live(), actionCount(status, grants, tally), row.getDescription(),
            quotas.stream()
                .map(quota -> new RecruitmentResponse.Quota(quota.id(), quota.name(), quota.quota())).toList(),
            configuration.rounds(), configuration.questions(), people.stream().map(id -> personIn(names, id)).toList(),
            configuration.criteria(), judging.criteriaLocked(row), personIn(accounts.namesOf(List.of(row.getCreatedBy())), row.getCreatedBy()),
            row.getCreatedAt(), !now.isBefore(row.getOpensAt()), ApplicationProgress.statsOf(configuration.rounds(), progress.of(visible, configuration))
                .stream().filter(stat -> grants.contains(Permission.REC_01)).toList(),
            row.getFinalizedAt(), row.getResponseDays(),
            row.getFinalizedAt() == null || !grants.contains(Permission.REC_01) ? List.of() : DepartmentResults.of(quotas, visible), row.getClosedAt(),
            RecruitmentActions.of(status, grants, tally.hasAny(), judging.isJudge(row, viewerId) && !gate.dissolved(row.getClubId())), row.getVersion());
    }

    List<RecruitmentJudge> activeJudges(Recruitment row) {
        return judges.findByClubIdAndRecruitmentId(row.getClubId(), row.getId()).stream().filter(judge -> judge.getEndedAt() == null).toList();
    }

    static PersonName personIn(Map<UUID, PersonName> names, UUID id) {
        return names.getOrDefault(id, new PersonName(id, UNKNOWN_PERSON));
    }

    private List<RecruitmentApplication> applicationsOf(Recruitment row) {
        return applications.findByClubIdAndRecruitmentIdOrderBySubmittedAtAscIdAsc(row.getClubId(), row.getId());
    }

    private Map<UUID, ApplicationTally> talliesOf(List<Recruitment> rows) {
        return rows.isEmpty() ? Map.of() : ApplicationTally.of(applications.countByStatus(rows.stream().map(Recruitment::getId).toList()));
    }

    private static long actionCount(RecruitmentStatus status, Set<Permission> grants, ApplicationTally tally) {
        return grants.contains(Permission.REC_04) && status.reviewable() ? tally.submitted() : 0;
    }

    private static int quotaTotal(List<RecruitmentRequest.Quota> quotas) {
        return quotas.stream().mapToInt(RecruitmentRequest.Quota::quota).sum();
    }
}
