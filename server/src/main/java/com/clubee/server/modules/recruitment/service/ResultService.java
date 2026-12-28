package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.FinalizeRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentDepartment;
import com.clubee.server.modules.recruitment.dto.RecruitmentResponse;
import com.clubee.server.modules.recruitment.dto.ReserveCallRequest;
import com.clubee.server.modules.recruitment.dto.ResultProposal;
import com.clubee.server.modules.recruitment.dto.VersionRequest;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ResultService {
    private static final String FINALIZE = "error.recruitment.forbidden.finalize";
    private static final String CLOSE_REASON = "Đợt tuyển đã đóng";

    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final RecruitmentConfigurations configurations;
    private final RecruitmentDepartments departments;
    private final ApplicationProgressReader progress;
    private final ApplicationViews applicationViews;
    private final RecruitmentViews views;
    private final RecruitmentLifecycle lifecycle;
    private final RecruitmentNotices notices;
    private final RecruitmentAudit audit;
    private final RecruitmentGate gate;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ResultProposal proposal(UUID clubId, UUID actorId, UUID recruitmentId) {
        gate.read(clubId, actorId, Permission.REC_07, FINALIZE);
        var recruitment = recruitmentOf(clubId, recruitmentId);
        var configuration = configurations.of(recruitment);
        var live = liveOf(recruitment, configuration);
        var proposed = ResultRules.propose(configuration.quotas(), live);
        var summaries = applicationViews.summaries(recruitment, proposed.stream().map(row -> row.progress().application()).toList(), actorId).stream()
            .collect(Collectors.toMap(summary -> summary.id(), summary -> summary));
        return new ResultProposal(ResultRules.blockersOf(live), departments.quotasOf(clubId, configuration).stream()
            .map(department -> new RecruitmentResponse.Quota(department.id(), department.name(), department.quota())).toList(),
            proposed.stream().map(row -> new ResultProposal.Row(summaries.get(row.progress().application().getId()), row.rank(), row.decision(),
                row.departmentId(), row.reserveOrder())).toList(),
            ResultRules.DEFAULT_RESPONSE_DAYS, recruitment.getVersion());
    }

    @Transactional
    public RecruitmentResponse finalizeResults(UUID clubId, UUID actorId, UUID recruitmentId, FinalizeRequest request) {
        gate.write(clubId, actorId, Permission.REC_07, FINALIZE);
        var recruitment = recruitmentOf(clubId, recruitmentId);
        RecruitmentGate.requireVersion(request.version(), recruitment.getVersion(), "error.result.version");
        var now = Instant.now(clock);
        var status = recruitment.statusAt(now);
        if (status.decided()) throw new BusinessException(ErrorCode.RECRUITMENT_FINALIZED).withDetail("error.recruitment.finalized");
        if (status != RecruitmentStatus.REVIEWING) throw new BusinessException(ErrorCode.RECRUITMENT_STILL_OPEN);
        var configuration = configurations.of(recruitment);
        var live = liveOf(recruitment, configuration);
        long pending = live.stream().filter(row -> row.currentRoundId() != null).count();
        if (pending > 0) throw new BusinessException(ErrorCode.ROUNDS_INCOMPLETE, pending);
        var names = departments.namesOf(clubId);
        var form = FinalizeForm.parse(configuration.quotas(), live, request);
        if (!form.overQuota().isEmpty()) {
            throw new BusinessException(ErrorCode.QUOTA_EXCEEDED, form.overQuota().stream()
                .map(id -> names.getOrDefault(id, RecruitmentDepartments.UNKNOWN)).collect(Collectors.joining(", ")));
        }
        if (!form.errors().isEmpty()) throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.result.validation").withErrors(form.errors());
        var respondBy = now.plus(Duration.ofDays(form.responseDays()));
        for (var row : form.rows()) {
            var application = row.progress().application();
            switch (row.decision()) {
                case ADMITTED -> application.admit(row.departmentId(), names.getOrDefault(row.departmentId(), RecruitmentDepartments.UNKNOWN), respondBy);
                case RESERVE -> application.reserve(row.departmentId(), names.getOrDefault(row.departmentId(), RecruitmentDepartments.UNKNOWN), row.reserveOrder());
                case NOT_ADMITTED -> application.refuse();
            }
            applications.saveAndFlush(application);
            notices.resultDecided(recruitment, application, actorId);
        }
        recruitment.finalizeResults(now, form.responseDays());
        recruitments.saveAndFlush(recruitment);
        var decided = form.rows().stream().map(row -> row.progress().application().getStatus()).toList();
        audit.finalized(recruitment, actorId, decided);
        notices.resultsPublished(recruitment, decided.stream().filter(value -> value == ApplicationStatus.ADMITTED).count(), respondBy, actorId);
        return views.detail(recruitment, actorId);
    }

    @Transactional
    public RecruitmentResponse callReserve(UUID clubId, UUID actorId, UUID recruitmentId, ReserveCallRequest request) {
        gate.write(clubId, actorId, Permission.REC_08, "error.recruitment.forbidden.reserve");
        var recruitment = recruitmentOf(clubId, recruitmentId);
        RecruitmentGate.requireVersion(request.version(), recruitment.getVersion(), "error.reserve.version");
        var now = Instant.now(clock);
        if (recruitment.statusAt(now) != RecruitmentStatus.RESULTS) {
            throw new BusinessException(ErrorCode.RECRUITMENT_NOT_FINALIZED).withDetail("error.reserve.notFinalized");
        }
        var rows = applicationsOf(recruitment);
        var department = QueryParams.uuid(request.departmentId()).flatMap(id -> departments.quotasOf(clubId, configurations.of(recruitment)).stream()
            .filter(candidate -> candidate.id().equals(id)).findFirst()).orElseThrow(ResultService::departmentInvalid);
        var result = DepartmentResults.of(List.of(department), rows).getFirst();
        if (result.freeSlots() == 0) throw new BusinessException(ErrorCode.NO_FREE_SLOT, department.name());
        var next = rows.stream().filter(row -> waitsFor(row, department)).min(Comparator.comparing(RecruitmentApplication::getReserveOrder))
            .orElseThrow(() -> new BusinessException(ErrorCode.NO_RESERVE, department.name()));
        next.admit(department.id(), department.name(), now.plus(Duration.ofDays(recruitment.getResponseDays())));
        applications.saveAndFlush(next);
        recruitment.reserveCalled();
        recruitments.saveAndFlush(recruitment);
        audit.reserveCalled(recruitment, actorId, department.name());
        notices.reserveAdmitted(recruitment, next, actorId);
        return views.detail(recruitment, actorId);
    }

    @Transactional
    public RecruitmentResponse close(UUID clubId, UUID actorId, UUID recruitmentId, VersionRequest request) {
        gate.write(clubId, actorId, Permission.REC_03, "error.recruitment.forbidden.close");
        var recruitment = recruitmentOf(clubId, recruitmentId);
        RecruitmentGate.requireVersion(request.version(), recruitment.getVersion(), "error.closure.version");
        if (recruitment.statusAt(Instant.now(clock)) != RecruitmentStatus.RESULTS) {
            throw new BusinessException(ErrorCode.RECRUITMENT_NOT_FINALIZED).withDetail("error.closure.notFinalized");
        }
        long waiting = applicationsOf(recruitment).stream().filter(row -> row.getStatus() == ApplicationStatus.ADMITTED).count();
        if (waiting > 0) throw new BusinessException(ErrorCode.RESPONSES_PENDING, waiting);
        lifecycle.finish(recruitment, actorId, RecruitmentAudit.CLOSE, CLOSE_REASON);
        return views.detail(recruitment, actorId);
    }

    private List<ApplicationProgress> liveOf(Recruitment recruitment, RecruitmentConfiguration configuration) {
        return progress.of(applicationsOf(recruitment).stream().filter(row -> row.getStatus() != ApplicationStatus.WITHDRAWN).toList(), configuration);
    }

    private List<RecruitmentApplication> applicationsOf(Recruitment recruitment) {
        return applications.findByClubIdAndRecruitmentIdOrderBySubmittedAtAscIdAsc(recruitment.getClubId(), recruitment.getId());
    }

    private Recruitment recruitmentOf(UUID clubId, UUID recruitmentId) {
        return recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    private static boolean waitsFor(RecruitmentApplication row, RecruitmentDepartment department) {
        return row.getStatus() == ApplicationStatus.RESERVE && department.id().equals(row.getOutcomeDepartmentId());
    }

    private static BusinessException departmentInvalid() {
        return new BusinessException(ErrorCode.VALIDATION).withDetail("error.reserve.department")
            .withErrors(List.of(new FieldErrorDetail("departmentId", "Chọn ban có chỉ tiêu trong đợt.")));
    }
}
