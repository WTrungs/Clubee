package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.recruitment.dto.AdmissionResponseRequest;
import com.clubee.server.modules.recruitment.dto.MyApplication;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdmissionService {
    private static final String ACCEPT = "ACCEPT";
    private static final String DECLINE = "DECLINE";

    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final MyApplicationLock mine;
    private final MyApplicationViews views;
    private final RecruitmentClubs clubs;
    private final RecruitmentGate gate;
    private final DepartmentQuery departments;
    private final MembershipQuery memberships;
    private final MembershipLedger ledger;
    private final RecruitmentNotices notices;
    private final RecruitmentAudit audit;
    private final ClubMutationLock locks;
    private final Clock clock;

    @Transactional
    public MyApplication respond(UUID applicationId, UUID accountId, AdmissionResponseRequest request) {
        var application = mine.acquire(applicationId, accountId);
        RecruitmentGate.requireVersion(request.version(), application.getVersion(), "error.application.version");
        var now = Instant.now(clock);
        if (application.getStatus() != ApplicationStatus.ADMITTED) throw new BusinessException(ErrorCode.APPLICATION_NOT_ADMITTED);
        if (!application.respondableAt(now)) throw new BusinessException(ErrorCode.RESPONSE_EXPIRED);
        if (!ACCEPT.equals(request.decision()) && !DECLINE.equals(request.decision())) {
            throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.admission.decision")
                .withErrors(List.of(new FieldErrorDetail("decision", "Chọn Nhận hoặc Từ chối.")));
        }
        var recruitment = recruitmentOf(application);
        var club = clubs.of(application.getClubId());
        if (ACCEPT.equals(request.decision())) accept(application, recruitment, club, now);
        else {
            application.decline();
            applications.saveAndFlush(application);
            notices.admissionDeclined(recruitment, application);
        }
        return views.of(application, recruitment, club);
    }

    @Transactional
    public void expire(UUID clubId, UUID applicationId) {
        locks.acquire(clubId);
        var application = applications.findById(applicationId).orElse(null);
        if (application == null || application.getStatus() != ApplicationStatus.ADMITTED || application.respondableAt(Instant.now(clock))) return;
        application.decline();
        applications.saveAndFlush(application);
        notices.admissionExpired(recruitmentOf(application), application);
    }

    private void accept(RecruitmentApplication application, Recruitment recruitment, ClubMembershipPolicy club, Instant now) {
        gate.requireWritable(club.clubId());
        var current = memberships.findCurrent(club.clubId(), application.getAccountId()).orElse(null);
        if (current != null && current.canAccessClub()) {
            throw new BusinessException(ErrorCode.ALREADY_MEMBER).withStatus(HttpStatus.UNPROCESSABLE_CONTENT).withDetail("error.admission.alreadyMember");
        }
        var department = departments.findActive(club.clubId()).stream().filter(active -> active.id().equals(application.getOutcomeDepartmentId())).findFirst()
            .map(active -> new MainDepartment(active.id(), active.name()))
            .orElseThrow(() -> new BusinessException(ErrorCode.DEPARTMENT_CLOSED).withDetail("error.admission.departmentClosed"));
        application.accept();
        applications.saveAndFlush(application);
        enrol(application, recruitment, club, current, department, now);
        notices.admissionAccepted(recruitment, application, department.name());
    }

    private void enrol(RecruitmentApplication application, Recruitment recruitment, ClubMembershipPolicy club, MembershipView pending,
            MainDepartment department, Instant now) {
        var status = club.probationStep() ? MemberStatus.PROBATION : MemberStatus.ACTIVE;
        var change = new MembershipChange(application.getAccountId(), "Trúng tuyển " + recruitment.getName() + ".", now, DateText.dayOf(now));
        var member = pending == null ? ledger.admit(club.clubId(), application.getAccountId(), status, department, change)
            : ledger.approve(pending.id(), status, department, change);
        audit.memberAdmitted(member, notices.nameOf(application), pending == null ? null : pending.status(), change.reason());
    }

    private Recruitment recruitmentOf(RecruitmentApplication application) {
        return recruitments.findByClubIdAndId(application.getClubId(), application.getRecruitmentId())
            .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }
}
