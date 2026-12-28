package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.ApplicationDetail;
import com.clubee.server.modules.recruitment.dto.ApplicationFilter;
import com.clubee.server.modules.recruitment.dto.ApplicationSummary;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.FinalDecision;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RoundState;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApplicationService {
    private static final int PAGE_SIZE = 50;
    private static final String VIEW = "error.recruitment.forbidden.applications";

    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final RecruitmentGate gate;
    private final ApplicationViews views;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;

    @Transactional(readOnly = true)
    public PageResponse<ApplicationSummary> list(UUID clubId, UUID actorId, UUID recruitmentId, ApplicationFilter filter, int page, int size) {
        gate.read(clubId, actorId, Permission.REC_01, VIEW);
        var recruitment = recruitmentOf(clubId, recruitmentId);
        var outcome = outcomeOf(filter.outcome());
        var status = statusOf(filter.status());
        var configuration = configurations.of(recruitment);
        var round = roundFilter(filter, configuration);
        var search = SearchText.normalize(filter.q());
        var all = applications.findByClubIdAndRecruitmentIdOrderBySubmittedAtAscIdAsc(clubId, recruitmentId);
        var inRound = round == null ? all : progress.of(all, configuration).stream().filter(round).map(ApplicationProgress::application).toList();
        var rows = inRound.stream()
            .filter(row -> status == null || row.getStatus() == status)
            .filter(row -> outcome == null || ApplicationOutcomes.groupOf(row) == outcome)
            .filter(row -> blank(filter.departmentId()) || QueryParams.uuid(filter.departmentId()).filter(row::chose).isPresent())
            .filter(row -> SearchText.normalize(row.getApplicantName()).contains(search)).toList();
        if (outcome != null) rows = rows.stream().sorted(ApplicationOutcomes.byDepartmentThenOrder()).toList();
        return page(recruitment, rows, actorId, page, size);
    }

    @Transactional(readOnly = true)
    public ApplicationDetail get(UUID clubId, UUID actorId, UUID recruitmentId, UUID applicationId) {
        gate.read(clubId, actorId, Permission.REC_01, VIEW);
        var application = applications.findByClubIdAndRecruitmentIdAndId(clubId, recruitmentId, applicationId)
            .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        return views.detail(recruitmentOf(clubId, recruitmentId), application, actorId);
    }

    private PageResponse<ApplicationSummary> page(Recruitment recruitment, List<RecruitmentApplication> rows, UUID actorId, int page, int size) {
        var slice = Pages.slice(rows, page, size, PAGE_SIZE, Function.identity());
        return new PageResponse<>(views.summaries(recruitment, slice.content(), actorId), slice.page(), slice.size(), slice.totalElements(), slice.totalPages());
    }

    private Recruitment recruitmentOf(UUID clubId, UUID recruitmentId) {
        return recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    private static FinalDecision outcomeOf(String value) {
        if (blank(value)) return null;
        return Arrays.stream(FinalDecision.values()).filter(group -> group.name().equals(value)).findFirst()
            .orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withDetail("error.application.filter.outcome"));
    }

    private static ApplicationStatus statusOf(String value) {
        if (blank(value)) return null;
        return Arrays.stream(ApplicationStatus.values()).filter(status -> status.name().equals(value)).findFirst()
            .orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withDetail("error.application.filter.status"));
    }

    private static Predicate<ApplicationProgress> roundFilter(ApplicationFilter filter, RecruitmentConfiguration configuration) {
        if (blank(filter.roundId()) && blank(filter.roundState())) return null;
        var state = Arrays.stream(RoundState.values()).filter(value -> value.name().equals(filter.roundState())).findFirst();
        var round = QueryParams.uuid(filter.roundId()).filter(id -> configuration.rounds().stream().anyMatch(candidate -> candidate.id().equals(id)))
            .filter(id -> blank(filter.roundState()) || state.isPresent())
            .orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withDetail("error.application.filter.round"));
        return rounds -> rounds.matches(round, state.orElse(null));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
