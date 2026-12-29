package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.recruitment.dto.*;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.repository.ApplicationCount;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.RoundResultRepository;
import com.clubee.server.modules.recruitment.repository.ScorecardRepository;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RecruitmentServiceTest {
    @Mock RecruitmentRepository recruitments;
    @Mock RecruitmentJudgeRepository judges;
    @Mock MembershipQuery memberships;
    @Mock ClubPermissionQuery permissions;
    @Mock ScopedPermissionQuery scoped;
    @Mock DepartmentQuery departments;
    @Mock AccountDirectory accounts;
    @Mock ClubMutationLock locks;
    @Mock RecruitmentPositionRecorder positions;
    @Mock AuditTrail trail;
    @Mock RecruitmentApplicationRepository applications;
    @Mock RoundResultRepository results;
    @Mock ScorecardRepository scorecards;
    @Mock ClubQuery clubs;
    @Mock ClubDirectoryQuery clubDirectory;

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID club = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID recruitmentId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-12-28T17:00:00Z");
    private RecruitmentService service;

    @BeforeEach
    void setup() {
        var clock = Clock.fixed(now, ZoneId.of("Asia/Ho_Chi_Minh"));
        var configurations = new RecruitmentConfigurations(json);
        var names = new RecruitmentDepartments(departments);
        var audit = new RecruitmentAudit(trail);
        var gate = new RecruitmentGate(memberships, permissions, scoped, clubs, locks);
        var judging = new RecruitmentJudging(judges, scorecards, gate);
        var views = new RecruitmentViews(configurations, names, gate, judges, applications,
            new ApplicationProgressReader(results), judging, accounts, clock);
        var lifecycle = new RecruitmentLifecycle(positions, judges, recruitments, clock, locks, audit);
        service = new RecruitmentService(recruitments, judges, memberships, departments, accounts, locks, positions, audit,
            new RecruitmentSnapshots(configurations, names, views, accounts), VALIDATORS.getValidator(), clubs, clubDirectory, clock, applications, configurations, gate, views, lifecycle, judging);
    }

    @AfterAll
    static void closeValidators() {
        VALIDATORS.close();
    }

    @Test
    void blocksWritesToMissingAndDissolvedClubsBeforeAssignmentChanges() {
        assertThatThrownBy(() -> service.update(club, actor, recruitmentId, request(List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("CLUB_NOT_FOUND");
        when(clubs.find(club)).thenReturn(Optional.of(new ClubSnapshot(club, "CLB mẫu", LocalDate.now(), true)));
        assertThatThrownBy(() -> service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(0L, "Dừng tuyển")))
            .isInstanceOf(BusinessException.class).hasMessage("NOT_A_MEMBER");
        when(memberships.findCurrent(club, actor)).thenReturn(Optional.of(membership(actor)));
        assertThatThrownBy(() -> service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(0L, "Dừng tuyển")))
            .isInstanceOf(BusinessException.class).hasMessage("CLUB_DISSOLVED");
        verify(locks, times(3)).acquire(club);
        verifyNoInteractions(positions, judges, recruitments, trail);
    }

    @Test
    void suspendedClubCannotOpenRecruitment() {
        ready();
        assertThatThrownBy(() -> service.create(club, actor, request(List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("INVALID_TRANSITION");
        verifyNoInteractions(recruitments, positions, trail);
    }

    @Test
    void invalidClosingTimeReturnsValidationBeforeSaving() {
        ready();
        when(clubDirectory.findActiveClub(club)).thenReturn(Optional.of(new com.clubee.server.modules.club.api.ClubSummaryRef(club, "CLB mẫu")));
        var request = new RecruitmentRequest("Đợt tuyển mẫu", "", now.plusSeconds(60), now.plusSeconds(30),
            List.of(new RecruitmentRequest.Quota(UUID.randomUUID(), 5)), List.of(new RecruitmentRequest.Round(null, "Lọc đơn")), List.of(), List.of(), List.of(), null);
        assertThatThrownBy(() -> service.create(club, actor, request)).hasMessage("VALIDATION");
        verify(recruitments, never()).saveAndFlush(any());
    }

    @Test
    void requiresActiveMembershipAndPermissionBeforeWriting() {
        when(clubs.find(club)).thenReturn(Optional.of(new ClubSnapshot(club, "CLB mẫu", LocalDate.now(), false)));
        assertThatThrownBy(() -> service.update(club, actor, recruitmentId, request(List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("NOT_A_MEMBER");
        when(memberships.findCurrent(club, actor)).thenReturn(Optional.of(membership(actor)));
        when(permissions.permissionsOf(club, actor)).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.RESOLVED, Map.of()));
        assertThatThrownBy(() -> service.update(club, actor, recruitmentId, request(List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("FORBIDDEN");
        verifyNoInteractions(recruitments, positions, trail);
    }

    @Test
    void identicalJudgeSetInAnotherOrderIsNoOp() {
        ready();
        var row = existing(now.plusSeconds(60), now.plusSeconds(120));
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        when(judges.findByClubIdAndRecruitmentId(club, recruitmentId)).thenReturn(List.of(
            RecruitmentJudge.assign(club, recruitmentId, first, actor), RecruitmentJudge.assign(club, recruitmentId, second, actor)));
        var result = service.update(club, actor, recruitmentId, request(List.of(second, first)));
        assertThat(result.version()).isZero();
        assertThat(row.getAssignmentRevision()).isZero();
        verify(recruitments, never()).saveAndFlush(any());
        verify(judges, never()).saveAndFlush(any());
        verifyNoInteractions(positions, trail);
    }

    @Test
    void changedJudgesDirtyParentOnlyAfterChildFlushes() {
        ready();
        var row = existing(now.plusSeconds(60), now.plusSeconds(120));
        var judge = UUID.randomUUID();
        when(memberships.findCurrent(club, judge)).thenReturn(Optional.of(membership(judge)));
        when(judges.findByClubIdAndRecruitmentId(club, recruitmentId)).thenReturn(List.of(), List.of(), List.of(RecruitmentJudge.assign(club, recruitmentId, judge, actor)));
        doAnswer(invocation -> {
            assertThat(row.getAssignmentRevision()).isZero();
            return null;
        }).when(positions).grant(club, actor, judge, recruitmentId);
        service.update(club, actor, recruitmentId, request(List.of(judge)));
        assertThat(row.getAssignmentRevision()).isEqualTo(1);
        verify(recruitments).saveAndFlush(row);
        verify(trail).record(argThat(entry -> entry.action().equals("UPDATE_RECRUITMENT") && entry.before().equals(Map.of("judges", List.of()))
            && entry.after().equals(Map.of("judges", List.of("Không xác định")))));
    }

    @Test
    void staleVersionAndClosedRecruitmentDoNotWrite() {
        ready();
        var row = existing(now.minusSeconds(120), now.minusSeconds(60));
        ReflectionTestUtils.setField(row, "version", 2L);
        assertThatThrownBy(() -> service.update(club, actor, recruitmentId, request(List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("VERSION_CONFLICT");
        ReflectionTestUtils.setField(row, "version", 0L);
        row.close(now, "Dừng tuyển");
        assertThatThrownBy(() -> service.update(club, actor, recruitmentId, request(List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("RECRUITMENT_FINALIZED");
        verifyNoInteractions(positions, trail);
        verify(recruitments, never()).saveAndFlush(any());
    }

    @Test
    void cannotCloseEarlyOnceAnyoneApplied() {
        ready();
        var row = existing(now.minusSeconds(120), now.minusSeconds(60));
        when(applications.existsByClubIdAndRecruitmentId(club, recruitmentId)).thenReturn(true);
        assertThatThrownBy(() -> service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(0L, "Dừng tuyển")))
            .isInstanceOf(BusinessException.class).hasMessage("RECRUITMENT_HAS_APPLICATIONS")
            .satisfies(error -> assertThat(((BusinessException) error).getStatus().value()).isEqualTo(422));
        assertThat(row.getClosedAt()).isNull();
        verify(recruitments, never()).saveAndFlush(any());
        verifyNoInteractions(positions, judges, trail);
    }

    @Test
    void closesEarlyWithItsOwnActionWhenNobodyApplied() {
        ready();
        var row = existing(now.minusSeconds(120), now.plusSeconds(60));
        var closed = service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(0L, " Dừng tuyển "));
        assertThat(closed.status()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(closed.allowedActions()).containsExactly("VIEW_APPLICATIONS");
        assertThat(row.getCloseReason()).isEqualTo("Dừng tuyển");
        verify(positions).finish(club, actor, recruitmentId, "Dừng tuyển");
        verify(trail).record(argThat(entry -> entry.action().equals("EARLY_CLOSE_RECRUITMENT") && entry.objectLabel().equals("Đợt tuyển mẫu")
            && "Dừng tuyển".equals(entry.reason()) && entry.after().containsKey("closedAt")));
    }

    @Test
    void validatesVersionAndReasonBeforeClosing() {
        ready();
        existing(now.minusSeconds(120), now.minusSeconds(60));
        assertThatThrownBy(() -> service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(1L, "Dừng tuyển")))
            .hasMessage("VERSION_CONFLICT");
        for (String reason : new String[] {null, "abc", "a".repeat(501)}) {
            assertThatThrownBy(() -> service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(0L, reason)))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("reason"));
        }
        for (String action : new String[] {null, "CLOSE"}) {
            assertThatThrownBy(() -> service.earlyClose(club, actor, recruitmentId, new EarlyClosureRequest(action, 0L, "Dừng tuyển")))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getDetailKey()).isEqualTo("error.recruitment.action"));
        }
        verifyNoInteractions(positions, judges, trail);
    }

    @Test
    void countsApplicationsAndKeepsTimeBoundaries() {
        ready();
        var row = existing(now.plusSeconds(30), now.plusSeconds(60));
        assertThat(service.get(club, actor, recruitmentId).status()).isEqualTo(RecruitmentStatus.UPCOMING);
        row.change(row.getName(), row.getDescription(), now, now.plusSeconds(60), row.getConfiguration());
        var opened = service.get(club, actor, recruitmentId);
        assertThat(opened.status()).isEqualTo(RecruitmentStatus.OPEN);
        assertThat(opened.structureLocked()).isTrue();
        assertThat(opened.applicationCount()).isZero();
        assertThat(opened.allowedActions()).containsExactly("EDIT", "ASSIGN_JUDGES", "EARLY_CLOSE", "VIEW_APPLICATIONS", "REVIEW_ROUNDS");
        when(applications.countByStatus(List.of(recruitmentId))).thenReturn(List.of(
            new ApplicationCount(recruitmentId, ApplicationStatus.SUBMITTED, 2), new ApplicationCount(recruitmentId, ApplicationStatus.WITHDRAWN, 1)));
        var applied = service.get(club, actor, recruitmentId);
        assertThat(applied.applicationCount()).isEqualTo(2);
        assertThat(applied.actionCount()).isEqualTo(2);
        assertThat(applied.allowedActions()).doesNotContain("EARLY_CLOSE");
        row.change(row.getName(), row.getDescription(), now.minusSeconds(60), now, row.getConfiguration());
        assertThat(service.get(club, actor, recruitmentId).status()).isEqualTo(RecruitmentStatus.REVIEWING);
        row.close(now, "Dừng tuyển");
        assertThat(service.get(club, actor, recruitmentId).status()).isEqualTo(RecruitmentStatus.CLOSED);
    }

    @Test
    void wrongClubRecruitmentIsNotFound() {
        ready();
        assertThatThrownBy(() -> service.update(club, actor, recruitmentId, request(List.of())))
            .hasMessage("RECRUITMENT_NOT_FOUND");
        verify(recruitments).findByClubIdAndId(club, recruitmentId);
        verifyNoInteractions(positions, judges, trail);
    }

    private void ready() {
        when(clubs.find(club)).thenReturn(Optional.of(new ClubSnapshot(club, "CLB mẫu", LocalDate.of(2026, 1, 1), false)));
        when(memberships.findCurrent(club, actor)).thenReturn(Optional.of(membership(actor)));
        var role = Set.of(UUID.randomUUID());
        when(permissions.permissionsOf(club, actor)).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.RESOLVED,
            Map.of("REC-01", role, "REC-02", role, "REC-03", role, "REC-04", role, "REC-06", role)));
    }

    private Recruitment existing(Instant opens, Instant closes) {
        var config = json.writeValueAsString(new RecruitmentConfiguration(List.of(), List.of(), List.of(), List.of()));
        var row = Recruitment.create(club, actor, "Đợt tuyển mẫu", "Mô tả", opens, closes, config);
        ReflectionTestUtils.setField(row, "id", recruitmentId);
        when(recruitments.findByClubIdAndId(club, recruitmentId)).thenReturn(Optional.of(row));
        return row;
    }

    private RecruitmentRequest request(List<UUID> judgeIds) {
        return new RecruitmentRequest(null, null, null, null, null, null, null, judgeIds, null, 0L);
    }

    private MembershipView membership(UUID id) {
        return new MembershipView(UUID.randomUUID(), club, id, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1));
    }
}
