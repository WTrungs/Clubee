package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.*;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.SaveAppointmentsRequest;
import com.clubee.server.modules.term.dto.StartHandoverRequest;
import com.clubee.server.modules.term.repository.HandoverRepository;
import com.clubee.server.modules.term.service.HandoverReadService;
import com.clubee.server.modules.term.service.HandoverService;
import com.clubee.server.modules.term.service.TermPreparationService;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class HandoverIT {
    @Autowired HandoverService service;
    @Autowired HandoverReadService reader;
    @Autowired TermPreparationService preparation;
    @Autowired TermApi terms;
    @Autowired HandoverRepository handovers;
    @Autowired AccountRepository accounts;
    @Autowired MembershipRepository memberships;
    @Autowired DepartmentRepository departments;
    @Autowired ClubAccess access;
    @Autowired com.clubee.server.modules.org.repository.ClubRoleRepository roles;
    @Autowired com.clubee.server.modules.org.repository.ClubRolePermissionRepository rolePermissions;
    @Autowired com.clubee.server.modules.org.repository.PositionAssignmentRepository positions;
    @Autowired JdbcTemplate jdbc;

    @Test
    void persistsSessionAndElectionWithoutGrantingPositionsAndChecksVersion() {
        var f = fixture();
        var saved = service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to()));
        assertThat(terms.findCurrent(f.club()).orElseThrow().status()).isEqualTo(TermStatus.HANDING_OVER);
        assertThat(saved.toTerm().status()).isEqualTo(TermStatus.PREPARING);
        assertThat(saved.allowedActions()).contains("EDIT_APPOINTMENTS", "VIEW_HANDOVER");
        var row = new SaveAppointmentsRequest.Row("PRESIDENT", null, f.actor());
        var election = service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(row), saved.version()));
        assertThat(election.version()).isEqualTo(saved.version() + 1);
        assertThat(election.appointments()).singleElement().satisfies(item -> assertThat(item.eligible()).isTrue());
        assertThat(service.appointments(f.club(), saved.id(), f.actor())).isEqualTo(election);
        assertThat(jdbc.queryForObject("select count(*) from position_assignment where club_id = ?", Long.class, f.club())).isEqualTo(1L);
        code(() -> service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(), saved.version())), ErrorCode.VERSION_CONFLICT);
        code(() -> service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to())), ErrorCode.HANDOVER_EXISTS);
    }

    @Test
    void validatesCandidatesDepartmentsLimitsAndAtomicReplacement() {
        var f = fixture();
        var saved = service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to()));
        var valid = new SaveAppointmentsRequest.Row("PRESIDENT", null, f.actor());
        var invalid = new SaveAppointmentsRequest.Row("DEPARTMENT_HEAD", f.department(), f.actor());
        code(() -> service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(valid, invalid), saved.version())), ErrorCode.VALIDATION);
        code(() -> service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(Collections.nCopies(61, valid), saved.version())), ErrorCode.VALIDATION);
        code(() -> service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(valid, valid), saved.version())), ErrorCode.VALIDATION);
        code(() -> service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(valid), null)), ErrorCode.VALIDATION);
        assertThat(service.appointments(f.club(), saved.id(), f.actor()).appointments()).isEmpty();
        assertThat(service.candidates(f.club(), saved.id(), f.actor(), null, null, 0, 50).content()).hasSize(1);
        assertThat(service.candidates(f.club(), saved.id(), f.actor(), "absent", null, 0, 50).content()).isEmpty();
        code(() -> service.candidates(f.club(), saved.id(), f.actor(), null, null, 0, 201), ErrorCode.VALIDATION);
        var empty = service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(), saved.version()));
        assertThat(empty.version()).isGreaterThan(saved.version());
    }

    @Test
    void onlyEligibleIncomingBoardCanReadWithoutTermPermission() {
        var f = fixture();
        var incoming = account();
        memberships.saveAndFlush(Membership.of(f.club(), incoming, MemberStatus.ACTIVE, LocalDate.now(ClockConfig.ZONE), null, null));
        var saved = service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to()));
        code(() -> reader.detail(f.club(), saved.id(), incoming), ErrorCode.FORBIDDEN);
        service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(
            List.of(new SaveAppointmentsRequest.Row("PRESIDENT", null, incoming)), saved.version()));
        assertThat(reader.detail(f.club(), saved.id(), incoming).appointments()).hasSize(1);
        code(() -> service.appointments(f.club(), saved.id(), incoming), ErrorCode.FORBIDDEN);
        jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), incoming);
        code(() -> reader.detail(f.club(), saved.id(), incoming), ErrorCode.FORBIDDEN);
        assertThat(service.appointments(f.club(), saved.id(), f.actor()).appointments().getFirst().eligible()).isFalse();
        code(() -> service.start(f.club(), UUID.randomUUID(), new StartHandoverRequest(f.from(), f.to())), ErrorCode.NOT_A_MEMBER);
        code(() -> reader.detail(f.club(), UUID.randomUUID(), f.actor()), ErrorCode.HANDOVER_NOT_FOUND);
    }

    @Test
    void concurrentStartsCreateExactlyOneSession() throws Exception {
        var f = fixture();
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<String> task = () -> {
                latch.await();
                try { service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to())); return "OK"; }
                catch (BusinessException error) { return error.getErrorCode().name(); }
            };
            var a = executor.submit(task);
            var b = executor.submit(task);
            latch.countDown();
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS))).containsExactlyInAnyOrder("OK", "HANDOVER_EXISTS");
        }
        assertThat(handovers.findByClubIdOrderByCreatedAtDesc(f.club())).hasSize(1);
    }

    @Test
    void term03CustomRoleCanManageWithoutReadingSensitiveCatalogue() {
        var f = fixture();
        UUID manager = account();
        var today = LocalDate.now(ClockConfig.ZONE);
        memberships.saveAndFlush(Membership.of(f.club(), manager, MemberStatus.ACTIVE, today, null, null));
        var role = roles.saveAndFlush(com.clubee.server.modules.org.entity.ClubRole.custom(f.club(), "Điều phối nhiệm kỳ", 2,
            com.clubee.server.modules.org.entity.ScopeType.CLUB, "blue", f.actor()));
        rolePermissions.save(com.clubee.server.modules.org.entity.ClubRolePermission.of(role.getId(), "TERM-03"));
        var current = terms.findCurrent(f.club()).orElseThrow();
        positions.saveAndFlush(com.clubee.server.modules.org.entity.PositionAssignment.assigned(f.club(), manager, role,
            f.club(), today, current.endOn(), f.actor(), f.from(), null));
        var saved = service.start(f.club(), manager, new StartHandoverRequest(f.from(), f.to()));
        assertThat(saved.allowedActions()).containsExactly("EDIT_APPOINTMENTS");
        assertThat(service.appointments(f.club(), saved.id(), manager).id()).isEqualTo(saved.id());
        assertThat(service.candidates(f.club(), saved.id(), manager, null, null, 0, 50).content()).hasSize(2);
        code(() -> reader.detail(f.club(), saved.id(), manager), ErrorCode.FORBIDDEN);
    }

    @Test
    void concurrentElectionEditsHaveOneWinner() throws Exception {
        var f = fixture();
        var saved = service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to()));
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<String> task = () -> {
                latch.await();
                try {
                    service.save(f.club(), saved.id(), f.actor(), new SaveAppointmentsRequest(List.of(), saved.version()));
                    return "OK";
                } catch (BusinessException error) { return error.getErrorCode().name(); }
            };
            var a = executor.submit(task);
            var b = executor.submit(task);
            latch.countDown();
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS))).containsExactlyInAnyOrder("OK", "VERSION_CONFLICT");
        }
    }

    private Fixture fixture() {
        UUID club = UUID.randomUUID(), actor = account();
        var today = LocalDate.now(ClockConfig.ZONE);
        memberships.saveAndFlush(Membership.founder(club, actor, today));
        var current = terms.startFirstTerm(club, today, actor);
        access.initializeRoles(club);
        access.assignFounder(club, actor, today, current.endOn());
        var department = departments.saveAndFlush(Department.create(club, current.id(), "Nội dung", ""));
        var next = preparation.create(club, actor, new CreateTermRequest("Nhiệm kỳ tiếp theo", today.plusYears(1).toString(), today.plusYears(2).toString()));
        return new Fixture(club, actor, current.id(), next.id(), department.getId());
    }

    private UUID account() {
        var account = Account.register("term" + UUID.randomUUID() + "@example.test", "Thành viên thử nghiệm", "unused-test-password-hash");
        account.activate();
        return accounts.saveAndFlush(account).getId();
    }

    private static void code(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
            error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }

    private record Fixture(UUID club, UUID actor, UUID from, UUID to, UUID department) {
    }
}
