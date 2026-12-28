package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.club.dto.CreateClubRequest;
import com.clubee.server.modules.club.service.ClubService;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.RecruitmentRoleSource;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentResponse;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.roster.dto.MemberTransitionRequest;
import com.clubee.server.modules.roster.service.MemberTransitionService;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class RecruitmentLifecycleIT {
    @Autowired RecruitmentService service;
    @Autowired RecruitmentLifecycle lifecycle;
    @Autowired RecruitmentRepository recruitments;
    @Autowired RecruitmentJudgeRepository judges;
    @Autowired RecruitmentRoleSource source;
    @Autowired PositionAssignmentRepository positions;
    @Autowired ScopedPermissionQuery scoped;
    @Autowired ClubPermissionQuery permissions;
    @Autowired ClubAccess access;
    @Autowired ClubService clubs;
    @Autowired AccountRepository accounts;
    @Autowired MembershipProvisioning memberships;
    @Autowired MembershipRecords records;
    @Autowired MemberTransitionService members;
    @Autowired OrgProvisioning org;
    @Autowired TermApi terms;
    @Autowired PlatformTransactionManager transactions;
    @Autowired Clock clock;

    @Test
    void judgeAssignmentAndClosurePreserveExistingClubPermissions() {
        var actor = account();
        var club = UUID.fromString(clubs.create(actor, new CreateClubRequest("CLB quyền " + UUID.randomUUID(), "Q", "Học thuật", "Dữ liệu kiểm thử.")).id());
        var term = terms.findCurrent(club).orElseThrow();
        var department = org.createDepartmentIfMissing(club, term.id(), "Ban chuyên môn", "", null, null);
        var before = permissions.permissionsOf(club, actor).roleIdsByPermission();
        assertThat(before).isNotEmpty();
        var recruitment = create(club, actor, department, actor);
        assertThat(permissions.permissionsOf(club, actor).roleIdsByPermission()).isEqualTo(before);
        assertThat(scoped.permissionsOf(club, actor, "RECRUITMENT", recruitment.id()).roleIdsByPermission()).containsKey("REC-01");
        new TransactionTemplate(transactions).executeWithoutResult(transaction ->
            lifecycle.finish(recruitments.findByClubIdAndId(club, recruitment.id()).orElseThrow(), actor, RecruitmentAudit.CLOSE, "Đợt tuyển đã đóng"));
        assertThat(permissions.permissionsOf(club, actor).roleIdsByPermission()).isEqualTo(before);
    }

    @Test
    void closingRealSourceEndsOnlyItsAssignmentsAndKeepsHistoryAndOtherScopes() {
        var actor = account();
        var person = account();
        var club = UUID.fromString(clubs.create(actor, new CreateClubRequest("CLB vòng đời " + UUID.randomUUID(), "VD", "Học thuật", "Dữ liệu kiểm thử.")).id());
        var term = terms.findCurrent(club).orElseThrow();
        var department = org.createDepartmentIfMissing(club, term.id(), "Ban chuyên môn", "", null, null);
        join(club, person, department, actor);
        var first = create(club, actor, department, person);
        var second = create(club, actor, department, person);
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", first.id()).roleIdsByPermission()).containsKey("REC-01");
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", UUID.randomUUID()).roleIdsByPermission()).isEmpty();
        assertThat(permissions.permissionsOf(club, person).roleIdsByPermission()).doesNotContainKey("REC-01");
        assertThat(access.accessOf(club, person).roles()).contains(PositionRole.JUDGE);

        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            var row = recruitments.findByClubIdAndId(club, first.id()).orElseThrow();
            row.change(row.getName(), row.getDescription(), Instant.now(clock).minusSeconds(7200), Instant.now(clock).minusSeconds(3600), row.getConfiguration());
            recruitments.saveAndFlush(row);
        });
        assertThat(service.get(club, person, first.id()).status()).isEqualTo(RecruitmentStatus.REVIEWING);
        assertThat(source.assigned(club, first.id(), person)).isTrue();

        new TransactionTemplate(transactions).executeWithoutResult(transaction ->
            lifecycle.finish(recruitments.findByClubIdAndId(club, first.id()).orElseThrow(), actor, RecruitmentAudit.CLOSE, "Đợt tuyển đã đóng"));
        assertThat(source.findScope(club, first.id()).orElseThrow().open()).isFalse();
        assertThat(source.assigned(club, first.id(), person)).isFalse();
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", first.id()).roleIdsByPermission()).doesNotContainKey("REC-01");
        assertThat(source.assigned(club, second.id(), person)).isTrue();
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", second.id()).roleIdsByPermission()).containsKey("REC-01");
        assertThat(judges.findByClubIdAndRecruitmentId(club, first.id())).singleElement()
            .satisfies(judge -> assertThat(judge.getEndedAt()).isNotNull());
        var history = positions.findByClubIdAndAccountId(club, person);
        assertThat(history).hasSize(2);
        assertThat(history.stream().filter(position -> first.id().equals(position.getScopeId()))).singleElement().satisfies(position -> {
            assertThat(position.getRevokedAt()).isNotNull();
            assertThat(position.getAssignmentSnapshot()).contains(first.name());
        });
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(transaction ->
            lifecycle.finish(recruitments.findByClubIdAndId(club, first.id()).orElseThrow(), actor, RecruitmentAudit.CLOSE, "Đợt tuyển đã đóng")))
            .hasMessage("INVALID_TRANSITION");
        assertThat(positions.findByClubIdAndAccountId(club, person)).hasSize(2);
        new TransactionTemplate(transactions).executeWithoutResult(transaction ->
            lifecycle.finish(recruitments.findByClubIdAndId(club, second.id()).orElseThrow(), actor, RecruitmentAudit.CLOSE, "Đợt tuyển đã đóng"));
        assertThat(access.accessOf(club, person).roles()).doesNotContain(PositionRole.JUDGE);
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", second.id()).roleIdsByPermission()).doesNotContainKey("REC-01");
        assertThat(positions.findByClubIdAndAccountId(club, person)).hasSize(2)
            .allSatisfy(position -> assertThat(position.getRevokedAt()).isNotNull());
    }

    @Test
    void removedJudgeLosesTheAssignmentAndDoesNotGetItBackAfterRejoining() {
        var actor = account();
        var person = account();
        var club = UUID.fromString(clubs.create(actor, new CreateClubRequest("CLB rời đi " + UUID.randomUUID(), "RD", "Học thuật", "Dữ liệu kiểm thử.")).id());
        var department = org.createDepartmentIfMissing(club, terms.findCurrent(club).orElseThrow().id(), "Ban chuyên môn", "", null, null);
        var membership = join(club, person, department, actor);
        var recruitment = create(club, actor, department, person);
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", recruitment.id()).roleIdsByPermission()).containsKey("REC-01");

        members.transition(club.toString(), actor, membership.toString(), new MemberTransitionRequest("REMOVE",
            records.find(club, membership).orElseThrow().version(), "Vắng nhiều buổi không báo.", null));

        assertThat(judges.findByClubIdAndRecruitmentId(club, recruitment.id())).singleElement()
            .satisfies(judge -> assertThat(judge.getEndedAt()).isNotNull());
        assertThat(positions.findByClubIdAndAccountId(club, person)).singleElement()
            .satisfies(position -> assertThat(position.getRevokeReason()).isEqualTo("Vắng nhiều buổi không báo."));
        join(club, person, department, actor);
        assertThat(source.assigned(club, recruitment.id(), person)).isFalse();
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", recruitment.id()).roleIdsByPermission()).doesNotContainKey("REC-01");
        assertThat(access.accessOf(club, person).roles()).doesNotContain(PositionRole.JUDGE);
        var current = service.get(club, actor, recruitment.id());
        assertThat(service.update(club, actor, recruitment.id(), new RecruitmentRequest(null, null, null, null, null, null, null,
            List.of(person), null, current.version())).judges()).hasSize(1);
        assertThat(scoped.permissionsOf(club, person, "RECRUITMENT", recruitment.id()).roleIdsByPermission()).containsKey("REC-01");
    }

    private UUID join(UUID club, UUID person, UUID department, UUID actor) {
        return memberships.createIfMissing(new MembershipSeed(club, person, MemberStatus.ACTIVE, LocalDate.now(clock), null,
            new MainDepartment(department, "Ban chuyên môn"), clock.instant(), null, null, null, null, null, null, actor));
    }

    private RecruitmentResponse create(UUID club, UUID actor, UUID department, UUID person) {
        var opens = Instant.now(clock).plusSeconds(86400);
        return service.create(club, actor, new RecruitmentRequest("Đợt tuyển mẫu", "Mô tả", opens, opens.plusSeconds(86400),
            List.of(new RecruitmentRequest.Quota(department, 5)), List.of(new RecruitmentRequest.Round(null, "Lọc đơn")),
            List.of(), List.of(person), List.of(), null));
    }

    private UUID account() {
        var account = Account.register("rec-" + UUID.randomUUID() + "@example.com", "Thành viên mẫu", "unused-test-password-hash");
        account.activate();
        return accounts.saveAndFlush(account).getId();
    }
}
