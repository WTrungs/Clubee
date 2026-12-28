package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.recruitment.dto.MyApplication;
import com.clubee.server.modules.recruitment.dto.OpenRecruitmentResponse;
import com.clubee.server.modules.recruitment.dto.PublicRecruitment;
import com.clubee.server.modules.recruitment.dto.RecruitmentClubRef;
import com.clubee.server.modules.recruitment.dto.SubmitApplicationRequest;
import com.clubee.server.modules.recruitment.dto.VersionRequest;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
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
public class ApplicantService {
    static final String ALREADY_MEMBER = "Bạn đang là thành viên hoặc đang chờ duyệt vào CLB này nên không nộp đơn được.";
    static final String NOT_ACCEPTING = "Đợt tuyển không ở thời gian nhận đơn.";
    static final String DISSOLVED = "CLB đã giải thể nên không nhận đơn nữa.";
    private static final int PAGE_SIZE = 20;

    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final RecruitmentConfigurations configurations;
    private final RecruitmentDepartments departments;
    private final RecruitmentClubs clubs;
    private final RecruitmentPeople people;
    private final RecruitmentGate gate;
    private final MyApplicationViews views;
    private final MembershipQuery memberships;
    private final ClubMutationLock locks;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<OpenRecruitmentResponse> open(String keyword, int page, int size) {
        var rows = recruitments.findOpen(Instant.now(clock));
        var policies = clubs.of(rows.stream().map(Recruitment::getClubId).toList());
        var search = SearchText.normalize(keyword);
        var matching = rows.stream().filter(row -> !policies.get(row.getClubId()).dissolved())
            .filter(row -> SearchText.normalize(row.getName() + " " + policies.get(row.getClubId()).name()).contains(search)).toList();
        return Pages.slice(matching, page, size, PAGE_SIZE, row -> new OpenRecruitmentResponse(row.getId(),
            new RecruitmentClubRef(row.getClubId(), policies.get(row.getClubId()).name()), row.getName(), row.getClosesAt(),
            departments.quotasOf(row.getClubId(), configurations.of(row))));
    }

    @Transactional(readOnly = true)
    public PublicRecruitment view(UUID recruitmentId, UUID accountId) {
        var row = recruitments.findById(recruitmentId).orElseThrow(ApplicantService::recruitmentNotFound);
        var status = row.statusAt(Instant.now(clock));
        var mine = applications.findByRecruitmentIdAndAccountId(recruitmentId, accountId);
        if (status != RecruitmentStatus.OPEN && mine.isEmpty() && !gate.isMember(row.getClubId(), accountId)) throw recruitmentNotFound();
        var club = clubs.of(row.getClubId());
        var configuration = configurations.of(row);
        return new PublicRecruitment(row.getId(), new RecruitmentClubRef(club.clubId(), club.name()), row.getName(), row.getDescription(),
            row.getOpensAt(), row.getClosesAt(), status, departments.quotasOf(club.clubId(), configuration), configuration.questions(),
            club.collectsStudentId(), mine.map(application -> views.of(application, row, club)).orElse(null),
            mine.isPresent() ? null : blockerOf(club, status, accountId));
    }

    @Transactional
    public MyApplication submit(UUID recruitmentId, UUID accountId, SubmitApplicationRequest request) {
        var clubId = recruitments.findClubIdById(recruitmentId).orElseThrow(ApplicantService::recruitmentNotFound);
        locks.acquire(clubId);
        var now = Instant.now(clock);
        var row = recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(ApplicantService::recruitmentNotFound);
        var status = row.statusAt(now);
        if (status == RecruitmentStatus.UPCOMING) throw recruitmentNotFound();
        if (applications.findByRecruitmentIdAndAccountId(recruitmentId, accountId).isPresent()) throw new BusinessException(ErrorCode.ALREADY_APPLIED);
        if (memberships.findCurrent(clubId, accountId).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_MEMBER).withStatus(HttpStatus.UNPROCESSABLE_CONTENT).withDetail("error.application.alreadyMember");
        }
        gate.requireWritable(clubId);
        if (status != RecruitmentStatus.OPEN) throw new BusinessException(ErrorCode.RECRUITMENT_NOT_OPEN);
        var form = ApplicationForm.parse(configurations.of(row), request);
        if (!form.errors().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.application.validation").withErrors(form.errors());
        }
        var club = clubs.of(clubId);
        if (club.collectsStudentId() && people.studentOf(club, accountId).isEmpty()) {
            throw new BusinessException(ErrorCode.STUDENT_INFO_MISSING).withDetail("error.application.studentInfo");
        }
        var names = departments.namesOf(clubId);
        var choices = form.choices().stream().map(id -> new DepartmentChoice(id, names.getOrDefault(id, RecruitmentDepartments.UNKNOWN))).toList();
        var applicant = people.profileOf(accountId).map(AccountProfile::fullName).orElse(RecruitmentViews.UNKNOWN_PERSON);
        var saved = applications.saveAndFlush(RecruitmentApplication.submit(row, accountId, applicant, choices, form.answers(), now));
        return views.of(saved, row, club);
    }

    @Transactional(readOnly = true)
    public List<MyApplication> mine(UUID accountId) {
        return views.of(applications.findByAccountIdOrderBySubmittedAtDescIdDesc(accountId));
    }

    @Transactional
    public MyApplication withdraw(UUID applicationId, UUID accountId, VersionRequest request) {
        var application = lockMine(applicationId, accountId);
        RecruitmentGate.requireVersion(request.version(), application.getVersion(), "error.application.version");
        var row = recruitments.findByClubIdAndId(application.getClubId(), application.getRecruitmentId()).orElseThrow(ApplicantService::recruitmentNotFound);
        var now = Instant.now(clock);
        if (!MyApplicationViews.withdrawable(application, row.statusAt(now))) throw new BusinessException(ErrorCode.APPLICATION_NOT_WITHDRAWABLE);
        application.withdraw(now);
        applications.saveAndFlush(application);
        return views.of(application, row, clubs.of(row.getClubId()));
    }

    private RecruitmentApplication lockMine(UUID applicationId, UUID accountId) {
        locks.acquire(applications.findClubIdOfMine(applicationId, accountId).orElseThrow(ApplicantService::notMine));
        return applications.findByIdAndAccountId(applicationId, accountId).orElseThrow(ApplicantService::notMine);
    }

    private String blockerOf(ClubMembershipPolicy club, RecruitmentStatus status, UUID accountId) {
        if (status != RecruitmentStatus.OPEN) return NOT_ACCEPTING;
        if (memberships.findCurrent(club.clubId(), accountId).isPresent()) return ALREADY_MEMBER;
        return club.dissolved() ? DISSOLVED : null;
    }

    private static BusinessException recruitmentNotFound() {
        return new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND);
    }

    private static BusinessException notMine() {
        return new BusinessException(ErrorCode.APPLICATION_NOT_FOUND).withDetail("error.application.notMine");
    }
}
