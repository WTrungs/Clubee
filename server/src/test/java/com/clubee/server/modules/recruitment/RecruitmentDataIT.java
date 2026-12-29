package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.club.dto.CreateClubRequest;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.service.ClubService;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.RecruitmentRoleSource;
import com.clubee.server.modules.org.api.RecruitmentPositionRecorder;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.recruitment.dto.EarlyClosureRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentResponse;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.service.RecruitmentService;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

@SpringBootTest
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class RecruitmentDataIT {
    @Autowired RecruitmentService service;
    @Autowired RecruitmentRoleSource source;
    @Autowired ClubService clubs;
    @Autowired AccountRepository accounts;
    @Autowired MembershipProvisioning memberships;
    @Autowired OrgProvisioning org;
    @Autowired TermApi terms;
    @Autowired ClubRoleRepository roles;
    @Autowired ClubRolePermissionRepository permissions;
    @Autowired PositionAssignmentRepository positions;
    @Autowired RecruitmentJudgeRepository judges;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;
    @MockitoSpyBean AuditTrail audit;
    @MockitoSpyBean RecruitmentPositionRecorder recorder;

    @Test
    void judgeOnlyAndCombinedUpdatesIncrementOnceWhileNoOpAndStaleRequestsDoNotWrite() {
        var fixture = fixture();
        var created = create(fixture);
        var judge = account();
        join(fixture, judge);

        var assigned = service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), null, List.of(judge)));
        var originalSnapshot = positions.findByClubIdAndAccountId(fixture.club(), judge).getFirst().getAssignmentSnapshot();
        assertThat(originalSnapshot).isNotBlank();
        assertThat(assigned.version()).isEqualTo(created.version() + 1);
        assertThat(source.assigned(fixture.club(), created.id(), judge)).isTrue();
        long audits = auditCount(created.id());
        long notifications = notificationCount(judge);

        var noOp = service.update(fixture.club(), fixture.actor(), created.id(), update(assigned.version(), null, List.of(judge)));
        assertThat(noOp.version()).isEqualTo(assigned.version());
        var sameContent = service.update(fixture.club(), fixture.actor(), created.id(), update(assigned.version(), assigned.name(), List.of(judge)));
        assertThat(sameContent.version()).isEqualTo(assigned.version());
        assertThat(judges.findByClubIdAndRecruitmentId(fixture.club(), created.id())).hasSize(1);
        assertThat(auditCount(created.id())).isEqualTo(audits);
        assertThat(notificationCount(judge)).isEqualTo(notifications);

        assertThatThrownBy(() -> service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), "Tên mới", List.of())))
            .isInstanceOf(BusinessException.class).hasMessage("VERSION_CONFLICT");
        assertThat(source.assigned(fixture.club(), created.id(), judge)).isTrue();
        assertThat(auditCount(created.id())).isEqualTo(audits);

        var removed = service.update(fixture.club(), fixture.actor(), created.id(), update(assigned.version(), "Đợt tuyển đã sửa", List.of()));
        assertThat(removed.version()).isEqualTo(assigned.version() + 1);
        assertThat(source.assigned(fixture.club(), created.id(), judge)).isFalse();
        var grantedAgain = service.update(fixture.club(), fixture.actor(), created.id(), update(removed.version(), null, List.of(judge)));
        assertThat(grantedAgain.version()).isEqualTo(removed.version() + 1);
        var history = judges.findByClubIdAndRecruitmentId(fixture.club(), created.id());
        assertThat(history).hasSize(2);
        assertThat(history.stream().filter(row -> row.getEndedAt() == null)).hasSize(1);
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), judge)).hasSize(2);
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), judge))
            .filteredOn(position -> position.getRevokedAt() != null)
            .singleElement().satisfies(position -> assertThat(position.getAssignmentSnapshot()).isEqualTo(originalSnapshot));
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), judge))
            .filteredOn(position -> position.getRevokedAt() == null)
            .singleElement().satisfies(position -> assertThat(position.getAssignmentSnapshot()).isNotBlank());
        assertThat(source.findScope(UUID.randomUUID(), created.id())).isEmpty();
        assertThat(source.assigned(UUID.randomUUID(), created.id(), judge)).isFalse();
    }

    @Test
    void invalidPersonDoesNotPartiallyReplaceExistingJudge() {
        var fixture = fixture();
        var created = create(fixture);
        var existing = account();
        var invalid = account();
        join(fixture, existing);
        var assigned = service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), null, List.of(existing)));
        long audits = auditCount(created.id());
        long notices = notificationCount(existing);

        assertThatThrownBy(() -> service.update(fixture.club(), fixture.actor(), created.id(), update(assigned.version(), null, List.of(invalid))))
            .hasMessage("VALIDATION");
        assertThat(service.get(fixture.club(), fixture.actor(), created.id()).version()).isEqualTo(assigned.version());
        assertThat(source.assigned(fixture.club(), created.id(), existing)).isTrue();
        assertThat(source.assigned(fixture.club(), created.id(), invalid)).isFalse();
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), existing)).singleElement()
            .satisfies(position -> assertThat(position.getRevokedAt()).isNull());
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), invalid)).isEmpty();
        assertThat(auditCount(created.id())).isEqualTo(audits);
        assertThat(notificationCount(existing)).isEqualTo(notices);
    }

    @Test
    void concurrentUpdatesWithSameVersionOnlyCommitOneAssignment() throws Exception {
        var fixture = fixture();
        var created = create(fixture);
        var first = account();
        var second = account();
        for (var person : List.of(first, second)) {
            join(fixture, person);
        }
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tasks = List.of(first, second).stream().map(person -> executor.submit(() -> {
                start.await();
                try {
                    service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), null, List.of(person)));
                    return "SUCCESS";
                } catch (BusinessException error) {
                    return error.getMessage();
                }
            })).toList();
            start.countDown();
            assertThat(List.of(tasks.get(0).get(), tasks.get(1).get())).containsExactlyInAnyOrder("SUCCESS", "VERSION_CONFLICT");
        }
        assertThat(service.get(fixture.club(), fixture.actor(), created.id()).version()).isEqualTo(created.version() + 1);
        assertThat(judges.findByClubIdAndRecruitmentId(fixture.club(), created.id())).hasSize(1);
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), first).size()
            + positions.findByClubIdAndAccountId(fixture.club(), second).size()).isEqualTo(1);
    }

    @Test
    void migrationAndProvisioningEnforceJudgeScopeAndKeepEndedHistory() {
        var fixture = fixture();
        var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(fixture.club(), PositionRole.JUDGE).orElseThrow();
        assertThat(role.getLevel()).isEqualTo(5);
        assertThat(role.getScopeType()).isEqualTo(ScopeType.RECRUITMENT);
        assertThat(permissions.findByRoleIdIn(List.of(role.getId()))).extracting(row -> row.getPermissionCode()).containsExactly("REC-01");
        var created = create(fixture);
        var judge = account();
        var first = judges.saveAndFlush(RecruitmentJudge.assign(fixture.club(), created.id(), judge, fixture.actor()));
        assertThatThrownBy(() -> judges.saveAndFlush(RecruitmentJudge.assign(fixture.club(), created.id(), judge, fixture.actor())))
            .isInstanceOf(DataIntegrityViolationException.class);
        first.finish(Instant.now(clock));
        judges.saveAndFlush(first);
        judges.saveAndFlush(RecruitmentJudge.assign(fixture.club(), created.id(), judge, fixture.actor()));
        assertThat(judges.findByClubIdAndRecruitmentId(fixture.club(), created.id())).hasSize(2);
        assertThatThrownBy(() -> judges.saveAndFlush(RecruitmentJudge.assign(UUID.randomUUID(), created.id(), judge, fixture.actor())))
            .isInstanceOf(DataIntegrityViolationException.class);

        var position = positions.saveAndFlush(PositionAssignment.judge(fixture.club(), judge, role, created.id(), LocalDate.now(clock), fixture.actor()));
        assertThatThrownBy(() -> positions.saveAndFlush(PositionAssignment.judge(fixture.club(), judge, role, created.id(), LocalDate.now(clock), fixture.actor())))
            .isInstanceOf(DataIntegrityViolationException.class);
        position.finishRecruitment(LocalDate.now(clock), Instant.now(clock), "Gỡ phân công");
        positions.saveAndFlush(position);
        positions.saveAndFlush(PositionAssignment.judge(fixture.club(), judge, role, created.id(), LocalDate.now(clock), fixture.actor()));
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), judge)).hasSize(2);
    }

    @Test
    void earlyCloseEndsJudgesOnceAndIsRefusedAfterAnApplication() {
        var fixture = fixture();
        var created = create(fixture);
        var judge = account();
        join(fixture, judge);
        var assigned = service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), null, List.of(judge)));
        long audits = auditCount(created.id());
        long notifications = notificationCount(judge);
        assertThat(assigned.allowedActions()).contains("EARLY_CLOSE");
        jdbc.update("""
            insert into recruitment_application (id, club_id, recruitment_id, account_id, applicant_name, status, choices, answers,
                submitted_at, withdrawn_at, created_at, updated_at, version)
            values (?, ?, ?, ?, 'Ứng viên mẫu', 'WITHDRAWN', '[]', '[]', now(), now(), now(), now(), 0)
            """, UUID.randomUUID(), fixture.club(), created.id(), judge);
        assertThatThrownBy(() -> service.earlyClose(fixture.club(), fixture.actor(), created.id(), new EarlyClosureRequest(assigned.version(), "Dừng tuyển")))
            .hasMessage("RECRUITMENT_HAS_APPLICATIONS");
        var current = service.get(fixture.club(), fixture.actor(), created.id());
        assertThat(current.version()).isEqualTo(assigned.version());
        assertThat(current.closedAt()).isNull();
        assertThat(current.applicationCount()).isZero();
        assertThat(current.allowedActions()).doesNotContain("EARLY_CLOSE");
        assertThat(source.assigned(fixture.club(), created.id(), judge)).isTrue();
        assertThat(auditCount(created.id())).isEqualTo(audits);
        assertThat(notificationCount(judge)).isEqualTo(notifications);

        jdbc.update("delete from recruitment_application where recruitment_id = ?", created.id());
        var closed = service.earlyClose(fixture.club(), fixture.actor(), created.id(), new EarlyClosureRequest(assigned.version(), "Dừng tuyển"));
        assertThat(closed.closedAt()).isNotNull();
        assertThat(source.assigned(fixture.club(), created.id(), judge)).isFalse();
        assertThat(jdbc.queryForList("select action from audit_log where object_id = ? order by seq desc limit 1", String.class, created.id().toString()))
            .containsExactly("EARLY_CLOSE_RECRUITMENT");
        assertThatThrownBy(() -> service.earlyClose(fixture.club(), fixture.actor(), created.id(), new EarlyClosureRequest(closed.version(), "Dừng tuyển")))
            .hasMessage("INVALID_TRANSITION");
        assertThat(auditCount(created.id())).isEqualTo(audits + 1);
    }

    private void join(Fixture fixture, UUID person) {
        memberships.createIfMissing(new MembershipSeed(fixture.club(), person, MemberStatus.ACTIVE, LocalDate.now(clock), null,
            new MainDepartment(fixture.department(), "Ban chuyên môn"), clock.instant(), null, null, null, null, null, null, fixture.actor()));
    }

    private Fixture fixture() {
        var actor = account();
        var club = UUID.fromString(clubs.create(actor, new CreateClubRequest("CLB thử nghiệm " + UUID.randomUUID(), "TN", "Học thuật", "Câu lạc bộ dữ liệu thử nghiệm.")).id());
        var term = terms.findCurrent(club).orElseThrow();
        var department = org.createDepartmentIfMissing(club, term.id(), "Ban chuyên môn", "", null, null);
        return new Fixture(club, actor, department);
    }

    @Test
    void assignmentWriteFailureRollsBackBothModules() {
        var fixture = fixture();
        var created = create(fixture);
        var first = account();
        var second = account();
        for (var person : List.of(first, second)) {
            join(fixture, person);
        }
        var assigned = service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), null, List.of(first)));
        long audits = auditCount(created.id());
        long notices = notificationCount(first);
        doThrow(new IllegalStateException("Assignment unavailable")).when(recorder).grant(fixture.club(), fixture.actor(), second, created.id());
        assertThatThrownBy(() -> service.update(fixture.club(), fixture.actor(), created.id(), update(assigned.version(), null, List.of(second))))
            .hasMessage("Assignment unavailable");
        assertThat(service.get(fixture.club(), fixture.actor(), created.id()).version()).isEqualTo(assigned.version());
        assertThat(source.assigned(fixture.club(), created.id(), first)).isTrue();
        assertThat(source.assigned(fixture.club(), created.id(), second)).isFalse();
        assertThat(judges.findByClubIdAndRecruitmentId(fixture.club(), created.id())).hasSize(1);
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), first)).singleElement()
            .satisfies(position -> assertThat(position.getRevokedAt()).isNull());
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), second)).isEmpty();
        assertThat(auditCount(created.id())).isEqualTo(audits);
        assertThat(notificationCount(first)).isEqualTo(notices);
    }

    @Test
    void finalAuditFailureRollsBackRecruitmentAssignmentsPositionsAndNotifications() {
        var fixture = fixture();
        var created = create(fixture);
        var first = account();
        var second = account();
        for (var person : List.of(first, second)) {
            join(fixture, person);
        }
        var assigned = service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), null, List.of(first)));
        long audits = auditCount(created.id());
        long firstNotices = notificationCount(first);
        long secondNotices = notificationCount(second);
        AuditTrail target = AopTestUtils.getUltimateTargetObject(audit);
        doThrow(new IllegalStateException("Audit unavailable")).when(target).record(argThat(entry -> "UPDATE_RECRUITMENT".equals(entry.action())));
        assertThatThrownBy(() -> service.update(fixture.club(), fixture.actor(), created.id(), update(assigned.version(), "Tên thay đổi", List.of(second))))
            .hasMessage("Audit unavailable");
        var current = service.get(fixture.club(), fixture.actor(), created.id());
        assertThat(current.version()).isEqualTo(assigned.version());
        assertThat(current.name()).isEqualTo(assigned.name());
        assertThat(source.assigned(fixture.club(), created.id(), first)).isTrue();
        assertThat(source.assigned(fixture.club(), created.id(), second)).isFalse();
        assertThat(judges.findByClubIdAndRecruitmentId(fixture.club(), created.id())).hasSize(1);
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), first)).singleElement().satisfies(position -> assertThat(position.getRevokedAt()).isNull());
        assertThat(positions.findByClubIdAndAccountId(fixture.club(), second)).isEmpty();
        assertThat(auditCount(created.id())).isEqualTo(audits);
        assertThat(notificationCount(first)).isEqualTo(firstNotices);
        assertThat(notificationCount(second)).isEqualTo(secondNotices);
    }

    @Test
    void auditKeepsOnlyReadableChangedFields() {
        var fixture = fixture();
        var created = create(fixture);
        assertThat(auditFields(created.id(), "CREATE_RECRUITMENT", "after_data")).contains("name", "opensAt", "closesAt", "quotas", "rounds")
            .doesNotContain("id", "version", "allowedActions", "judges");
        var judge = account();
        join(fixture, judge);
        service.update(fixture.club(), fixture.actor(), created.id(), update(created.version(), "Tên thay đổi", List.of(judge)));
        assertThat(auditFields(created.id(), "UPDATE_RECRUITMENT", "before_data")).containsExactlyInAnyOrder("name", "judges");
        assertThat(auditFields(created.id(), "UPDATE_RECRUITMENT", "after_data")).containsExactlyInAnyOrder("name", "judges");
        assertThat(jdbc.queryForObject("select after_data::text from audit_log where object_id = ? and action = 'UPDATE_RECRUITMENT'", String.class, created.id().toString()))
            .contains("Tên thay đổi", "Thành viên mẫu").doesNotContain(judge.toString());
        assertThat(jdbc.queryForObject("select after_data ->> 'quotas' from audit_log where object_id = ? and action = 'CREATE_RECRUITMENT'", String.class, created.id().toString()))
            .contains("Ban chuyên môn (");
        assertThat(jdbc.queryForObject("select after_data ->> 'opensAt' from audit_log where object_id = ? and action = 'CREATE_RECRUITMENT'", String.class, created.id().toString()))
            .matches("08:00 \\d{2}/\\d{2}/\\d{4}");
    }

    private List<String> auditFields(UUID id, String action, String column) {
        return jdbc.queryForList("select jsonb_object_keys(" + column + "::jsonb) from audit_log where object_id = ? and action = ?", String.class, id.toString(), action);
    }

    private UUID account() {
        var account = Account.register("rec-" + UUID.randomUUID() + "@example.com", "Thành viên mẫu", "unused-test-password-hash");
        account.activate();
        return accounts.saveAndFlush(account).getId();
    }

    private RecruitmentResponse create(Fixture fixture) {
        var opens = LocalDate.now(clock).plusDays(1).atTime(8, 0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
        var result = service.create(fixture.club(), fixture.actor(), new RecruitmentRequest("Đợt tuyển mẫu", "Mô tả",
            opens, opens.plusSeconds(86400),
            List.of(new RecruitmentRequest.Quota(fixture.department(), 5)),
            List.of(new RecruitmentRequest.Round(null, "Lọc đơn")), List.of(), List.of(), List.of(), null));
        var loaded = service.get(fixture.club(), fixture.actor(), result.id());
        assertThat(loaded.opensAt()).isEqualTo(opens);
        assertThat(loaded.opensAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).getHour()).isEqualTo(8);
        assertThat(loaded.closesAt()).isEqualTo(opens.plusSeconds(86400));
        return result;
    }

    private RecruitmentRequest update(long version, String name, List<UUID> ids) {
        return new RecruitmentRequest(name, null, null, null, null, null, null, ids, null, version);
    }

    private long auditCount(UUID id) {
        return jdbc.queryForObject("select count(*) from audit_log where object_id = ?", Long.class, id.toString());
    }

    private long notificationCount(UUID account) {
        return jdbc.queryForObject("select count(*) from notification_recipient where account_id = ?", Long.class, account);
    }

    private record Fixture(UUID club, UUID actor, UUID department) {
    }
}
