package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.*;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.*;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.org.entity.*;
import com.clubee.server.modules.org.repository.*;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.dto.*;
import com.clubee.server.modules.term.repository.*;
import com.clubee.server.modules.term.service.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@Import({TestcontainersConfig.class, HandoverCompletionIT.Failure.class})
class HandoverCompletionIT {
    @Autowired HandoverCompletionService completion;
    @Autowired TermHistoryService history;
    @Autowired com.clubee.server.modules.finance.repository.FinanceTransactionRepository transactions;
    @Autowired HandoverService service;
    @Autowired HandoverReadService reader;
    @Autowired TermPreparationService preparation;
    @Autowired TermApi terms;
    @Autowired AccountRepository accounts;
    @Autowired MembershipRepository memberships;
    @Autowired ClubAccess access;
    @Autowired ClubRoleRepository roles;
    @Autowired ClubRolePermissionRepository permissions;
    @Autowired PositionAssignmentRepository positions;
    @Autowired DepartmentRepository departments;
    @Autowired HandoverConfirmationService confirmations;
    @Autowired com.clubee.server.modules.finance.repository.FundRepository funds;
    @Autowired com.clubee.server.modules.event.repository.EventRepository eventRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired Failure failure;
    private final JsonMapper json = JsonMapper.builder().build();

    static class Failure {
        final AtomicReference<UUID> club = new AtomicReference<>();
        @EventListener
        public void fail(HandoverChanged event) {
            if (event.action().equals("HANDOVER_COMPLETE") && event.clubId().equals(club.get())) throw new IllegalStateException("Injected audit failure");
        }
    }

    @Test
    void completesAtomicallyAndReelectionKeepsOnlyNewAuthority() {
        var f = fixture();
        var custom = roles.saveAndFlush(ClubRole.custom(f.club(), "Thư ký nhiệm kỳ", 4, ScopeType.CLUB, "blue", f.actor()));
        var old = terms.findCurrent(f.club()).orElseThrow();
        positions.saveAndFlush(PositionAssignment.assigned(f.club(), f.actor(), custom, f.club(), old.startOn(), old.endOn(), f.actor(), f.from(), null));
        positions.saveAndFlush(PositionAssignment.assigned(f.club(), f.actor(), custom, f.club(), today().plusDays(10), old.endOn(), f.actor(), f.from(), null));
        var ready = ready(f, f.actor());
        assertThat(ready.completionPreview().endingPositionCount()).isEqualTo(3);
        assertThat(ready.blockers()).isEmpty();
        assertThat(ready.allowedActions()).contains("COMPLETE");
        var done = complete(f, ready);
        assertThat(done.status()).isEqualTo("COMPLETED");
        var historical = history.overview(f.club(), f.from(), f.actor());
        assertThat(historical.capturedAt()).isNotNull();
        assertThat(historical.board()).anySatisfy(row -> assertThat(row.roleName()).isEqualTo("Thư ký nhiệm kỳ"));
        assertThat(historical.board()).noneSatisfy(row -> assertThat(row.startOn()).isAfter(today()));
        assertThat(done.completedBy().id()).isEqualTo(f.actor());
        assertThat(done.completedAt()).isNotNull();
        assertThat(done.allowedActions()).isEmpty();
        assertThat(done.blockers()).isEmpty();
        assertThat(done.completionPreview()).isNull();
        assertThat(done.fromTerm().status()).isEqualTo(TermStatus.CLOSED);
        assertThat(done.fromTerm().endOn()).isEqualTo(today().minusDays(1));
        assertThat(done.toTerm().startOn()).isEqualTo(today());
        assertThat(terms.findCurrent(f.club()).orElseThrow().id()).isEqualTo(f.to());
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> p.getTermId().equals(f.from())))
            .allSatisfy(p -> assertThat(p.getRevokedAt()).isNotNull());
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> p.getTermId().equals(f.to())))
            .singleElement().satisfies(p -> {
                assertThat(p.getRevokedAt()).isNull();
                assertThat(p.getAssignmentSnapshot()).isNotBlank();
            });
        assertThat(departments.findByIdAndClubId(f.department(), f.club()).orElseThrow().getTermId()).isEqualTo(f.to());
        assertThat(reader.detail(f.club(), ready.id(), f.actor())).isEqualTo(done);
        code(() -> complete(f, ready), ErrorCode.VERSION_CONFLICT);
        code(() -> complete(f, done), ErrorCode.HANDOVER_CLOSED);
        custom.change("Tên chức vụ mới", "blue", 4);
        roles.saveAndFlush(custom);
        var department = departments.findByIdAndClubId(f.department(), f.club()).orElseThrow();
        department.change("Tên ban mới", department.getDescription());
        departments.saveAndFlush(department);
        assertThat(history.overview(f.club(), f.from(), f.actor())).isEqualTo(historical);

    }

    @Test
    void overviewIncludesOpeningBalanceAndTransfersInBothDirections() {
        var f = fixture();
        var general = funds.saveAndFlush(com.clubee.server.modules.finance.entity.Fund.general(f.club()));
        var event = funds.saveAndFlush(com.clubee.server.modules.finance.entity.Fund.event(f.club(), UUID.randomUUID()));
        var now = java.time.Instant.now();
        transactions.saveAndFlush(com.clubee.server.modules.finance.entity.FinanceTransaction.income(general, 500,
            com.clubee.server.modules.finance.entity.FinanceCategory.MEMBER_DUES, "Số dư trước kỳ", today().minusDays(31), f.actor(), now));
        transactions.saveAndFlush(com.clubee.server.modules.finance.entity.FinanceTransaction.income(general, 1000,
            com.clubee.server.modules.finance.entity.FinanceCategory.MEMBER_DUES, "Thu trong kỳ", today().minusDays(2), f.actor(), now));
        transactions.saveAndFlush(com.clubee.server.modules.finance.entity.FinanceTransaction.transfer(general, event, 200,
            "Chuyển ra", f.actor(), today().minusDays(2), now));
        transactions.saveAndFlush(com.clubee.server.modules.finance.entity.FinanceTransaction.transfer(event, general, 300,
            "Chuyển vào", f.actor(), today().minusDays(2), now));
        var overview = history.overview(f.club(), f.from(), f.actor());
        assertThat(overview.generalFund()).isEqualTo(new TermHistoryData.Fund(general.getId(), 500, 1300, 200, 1600));
        var ledger = history.ledger(f.club(), f.from(), f.actor(), 0, 1);
        assertThat(ledger.totalElements()).isEqualTo(3);
        assertThat(ledger.totalPages()).isEqualTo(3);
        assertThat(ledger.content()).hasSize(1);
    }

    @Test
    void freezesLedgerAndRejectsMissingHistoryAndCrossClubAccess() {
        var f = fixture();
        var fund = funds.saveAndFlush(com.clubee.server.modules.finance.entity.Fund.general(f.club()));
        transactions.saveAndFlush(com.clubee.server.modules.finance.entity.FinanceTransaction.income(fund, 1000,
            com.clubee.server.modules.finance.entity.FinanceCategory.MEMBER_DUES, "Thu trước bàn giao", today().minusDays(2), f.actor(), java.time.Instant.now()));
        var session = ready(f, f.actor());
        var item = reader.items(f.club(), session.id(), f.actor(), "FUND", null, 0, 50).content().getFirst();
        confirmations.confirm(f.club(), session.id(), f.actor(), new HandoverConfirmationRequest(json.readTree(
            "{\"items\":[{\"itemId\":\"" + item.id() + "\",\"version\":" + item.version() + "}]}")), false);
        var ready = reader.detail(f.club(), session.id(), f.actor());
        complete(f, ready);
        var before = history.overview(f.club(), f.from(), f.actor());
        var ledger = history.ledger(f.club(), f.from(), f.actor(), 0, 50);
        assertThat(ledger.content()).hasSize(1);
        transactions.saveAndFlush(com.clubee.server.modules.finance.entity.FinanceTransaction.income(fund, 2000,
            com.clubee.server.modules.finance.entity.FinanceCategory.MEMBER_DUES, "Ghi sổ muộn", today().minusDays(2), f.actor(), java.time.Instant.now()));
        assertThat(history.overview(f.club(), f.from(), f.actor())).isEqualTo(before);
        assertThat(history.ledger(f.club(), f.from(), f.actor(), 0, 50)).isEqualTo(ledger);
        assertThat(history.ledger(f.club(), f.from(), f.actor(), 100, 50).content()).isEmpty();
        var other = fixture();
        code(() -> history.overview(f.club(), f.from(), other.actor()), ErrorCode.NOT_A_MEMBER);
        code(() -> history.overview(f.club(), other.from(), f.actor()), ErrorCode.TERM_NOT_FOUND);
        jdbc.update("delete from term_history where term_id = ?", f.from());
        code(() -> history.overview(f.club(), f.from(), f.actor()), ErrorCode.TERM_HISTORY_UNAVAILABLE);
    }

    @Test
    void rollsBackPositionsDepartmentsTermsSessionAndAuditOnLateFailure() {
        var f = fixture();
        var ready = ready(f, f.actor());
        var before = jdbc.queryForObject("select count(*) from audit_log where club_id = ?", Long.class, f.club());
        failure.club.set(f.club());
        try {
            assertThatThrownBy(() -> complete(f, ready)).isInstanceOf(IllegalStateException.class).hasMessage("Injected audit failure");
        } finally { failure.club.set(null); }
        assertThat(terms.findCurrent(f.club()).orElseThrow().id()).isEqualTo(f.from());
        assertThat(terms.findById(f.club(), f.to()).orElseThrow().status()).isEqualTo(TermStatus.PREPARING);
        assertThat(reader.detail(f.club(), ready.id(), f.actor())).isEqualTo(ready);
        assertThat(positions.findByClubId(f.club())).singleElement().satisfies(p -> assertThat(p.getRevokedAt()).isNull());
        assertThat(departments.findByIdAndClubId(f.department(), f.club()).orElseThrow().getTermId()).isEqualTo(f.from());
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ?", Long.class, f.club())).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from term_history where club_id = ?", Long.class, f.club())).isZero();
        assertThat(complete(f, ready).status()).isEqualTo("COMPLETED");
    }

    @Test
    void concurrentRequestsHaveOneWinnerWithoutDuplicateGrants() throws Exception {
        var f = fixture();
        var ready = ready(f, f.actor());
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<String> task = () -> {
                latch.await();
                try { complete(f, ready); return "OK"; }
                catch (BusinessException error) { return error.getErrorCode().name(); }
            };
            var a = executor.submit(task);
            var b = executor.submit(task);
            latch.countDown();
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder("OK", "VERSION_CONFLICT");
        }
        assertThat(jdbc.queryForObject("select count(*) from term_history where club_id = ?", Long.class, f.club())).isEqualTo(1L);
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> f.to().equals(p.getTermId()))).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from term where club_id = ? and status in ('RUNNING','HANDING_OVER')", Long.class, f.club())).isEqualTo(1L);
    }

    @Test
    void endsOverduePositionsHeldUntilHandoverAtTheActualTransferDate() {
        var f = fixture();
        jdbc.update("update term set end_on = ? where id = ?", today().minusDays(10), f.from());
        jdbc.update("update position_assignment set end_on = ? where term_id = ?", today().minusDays(10), f.from());
        var ready = ready(f, f.actor());
        assertThat(ready.completionPreview().endingPositionCount()).isEqualTo(1);
        assertThat(complete(f, ready).status()).isEqualTo("COMPLETED");
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> f.from().equals(p.getTermId())))
            .singleElement().satisfies(p -> assertThat(p.getRevokedOn()).isEqualTo(today().minusDays(1)));
    }

    @Test
    void rejectsDatesRolesAndGovernanceWithAllBlockersWithoutWrites() {
        var f = fixture();
        var ready = ready(f, f.actor());
        jdbc.update("update term set start_on = ? where id = ?", today().minusDays(1), f.from());
        jdbc.update("update position_assignment set start_on = ? where term_id = ?", today().minusDays(1), f.from());
        jdbc.update("update term set end_on = ?, start_on = ? where id = ?", today(), today().minusDays(10), f.to());
        var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.PRESIDENT).orElseThrow();
        jdbc.update("update org_club_role set archived_at = now() where id = ?", role.getId());
        code(() -> complete(f, ready), ErrorCode.FORBIDDEN);
        jdbc.update("update org_club_role set archived_at = null where id = ?", role.getId());
        var read = reader.detail(f.club(), ready.id(), f.actor());
        assertThat(read.blockers()).anyMatch(s -> s.contains("hôm qua")).anyMatch(s -> s.contains("sau hôm nay"));
        assertThatThrownBy(() -> complete(f, read)).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(ErrorCode.HANDOVER_BLOCKED);
            assertThat(e.getErrors()).hasSizeGreaterThanOrEqualTo(2).allSatisfy(error -> assertThat(error.field()).isEqualTo("blockers"));
        });
        assertThat(terms.findCurrent(f.club()).orElseThrow().status()).isEqualTo(TermStatus.HANDING_OVER);
    }

    @Test
    void customTerm05CanCompleteWithoutOtherTermPermissionsAndLosesAccessAfterwards() {
        var f = fixture();
        var manager = member(f.club());
        var role = roles.saveAndFlush(ClubRole.custom(f.club(), "Hoàn tất nhiệm kỳ", 3, ScopeType.CLUB, "blue", f.actor()));
        permissions.save(ClubRolePermission.of(role.getId(), "TERM-05"));
        var from = terms.findCurrent(f.club()).orElseThrow();
        positions.saveAndFlush(PositionAssignment.assigned(f.club(), manager, role, f.club(), from.startOn(), from.endOn(), f.actor(), f.from(), null));
        var ready = ready(f, f.actor());
        assertThat(reader.detail(f.club(), ready.id(), manager).allowedActions()).contains("COMPLETE").doesNotContain("SUBSTITUTE_CONFIRM", "EDIT_APPOINTMENTS");
        assertThat(completion.complete(f.club(), ready.id(), manager, request(ready.version())).status()).isEqualTo("COMPLETED");
        code(() -> reader.detail(f.club(), ready.id(), manager), ErrorCode.FORBIDDEN);
    }

    @Test
    void validatesStrictInputAndMembershipBeforeAnyMutation() {
        var f = fixture();
        var ready = ready(f, f.actor());
        for (var value : List.of("\"1\"", "1.5", "-1", "null", "9223372036854775808")) {
            code(() -> completion.complete(f.club(), ready.id(), f.actor(), new CompleteHandoverRequest(json.readTree("{\"action\":\"COMPLETE\",\"version\":" + value + "}"))), ErrorCode.VALIDATION);
        }
        code(() -> completion.complete(f.club(), ready.id(), f.actor(), new CompleteHandoverRequest(json.readTree("{\"action\":\"CANCEL\",\"version\":0}"))), ErrorCode.VALIDATION);
        code(() -> completion.complete(f.club(), ready.id(), UUID.randomUUID(), request(ready.version())), ErrorCode.NOT_A_MEMBER);
        code(() -> completion.complete(f.club(), UUID.randomUUID(), f.actor(), request(ready.version())), ErrorCode.HANDOVER_NOT_FOUND);
        var ordinary = member(f.club());
        code(() -> completion.complete(f.club(), ready.id(), ordinary, request(ready.version())), ErrorCode.FORBIDDEN);
        assertThat(reader.detail(f.club(), ready.id(), f.actor())).isEqualTo(ready);
    }

    @Test
    void appliesStructureAndLeadReplacementTogetherAndRollsBothBackOnFailure() {
        var f = fixture();
        var nextLead = member(f.club());
        var dropped = departments.saveAndFlush(Department.create(f.club(), f.from(), "Ban ngừng hoạt động", ""));
        var to = preparation.detail(f.club(), f.to(), f.actor());
        preparation.update(f.club(), f.to(), f.actor(), new UpdateTermRequest(null, null, null, List.of(
            new DepartmentPlanEntryRequest(null, f.department(), "Nội dung mới", "Mô tả mới", false),
            new DepartmentPlanEntryRequest(null, dropped.getId(), "Ban ngừng hoạt động", "", true),
            new DepartmentPlanEntryRequest(null, null, "Ban mới", "Mới thành lập", false)), to.version()));
        var now = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var event = eventRepository.saveAndFlush(com.clubee.server.modules.event.entity.Event.create(f.club(), "CLB thử", "Sự kiện đang mở", "",
            now.plusSeconds(86400), now.plusSeconds(172800), com.clubee.server.modules.event.entity.EventFormat.OFFLINE,
            "Hội trường", null, 50, null, false, false, com.clubee.server.modules.event.entity.EventStatus.APPROVED,
            f.actor(), f.actor(), f.actor()));
        var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.EVENT_LEAD).orElseThrow();
        var oldPosition = positions.saveAndFlush(PositionAssignment.assigned(f.club(), f.actor(), role, event.getId(), today(), null, f.actor(), null, event.getId()));
        var session = ready(f, f.actor());
        var item = reader.items(f.club(), session.id(), f.actor(), "EVENT", null, 0, 50).content().getFirst();
        confirmations.confirm(f.club(), session.id(), f.actor(), new HandoverConfirmationRequest(json.readTree(
            "{\"items\":[{\"itemId\":\"" + item.id() + "\",\"version\":" + item.version()
                + ",\"eventLead\":{\"action\":\"REPLACE\",\"userId\":\"" + nextLead + "\"}}]}")), false);
        var ready = reader.detail(f.club(), session.id(), f.actor());
        assertThat(ready.blockers()).isEmpty();
        assertThat(ready.completionPreview().leadReplacements()).hasSize(1);
        failure.club.set(f.club());
        try { assertThatThrownBy(() -> complete(f, ready)).isInstanceOf(IllegalStateException.class).hasMessage("Injected audit failure"); }
        finally { failure.club.set(null); }
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getLeadAccountId()).isEqualTo(f.actor());
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> oldPosition.getId().equals(p.getId())))
            .singleElement().satisfies(p -> assertThat(p.getRevokedAt()).isNull());
        assertThat(departments.findByIdAndClubId(dropped.getId(), f.club()).orElseThrow().getStatus()).isEqualTo(DepartmentStatus.ACTIVE);
        assertThat(departments.findByClubId(f.club())).hasSize(2);
        assertThat(complete(f, ready).status()).isEqualTo("COMPLETED");
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getLeadAccountId()).isEqualTo(nextLead);
        assertThat(departments.findByIdAndClubId(dropped.getId(), f.club()).orElseThrow().getStatus()).isEqualTo(DepartmentStatus.CLOSED);
        assertThat(departments.findByIdAndClubId(f.department(), f.club()).orElseThrow().getName()).isEqualTo("Nội dung mới");
        assertThat(departments.findByClubId(f.club()).stream().filter(d -> d.getStatus() == DepartmentStatus.ACTIVE))
            .hasSize(2).allSatisfy(d -> assertThat(d.getTermId()).isEqualTo(f.to()));
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> p.getRole() == PositionRole.EVENT_LEAD && p.getRevokedAt() == null))
            .singleElement().satisfies(p -> assertThat(p.getAccountId()).isEqualTo(nextLead));
    }

    @Test
    void concurrentElectionAndCompletionCannotBothUseTheSameVersion() throws Exception {
        var f = fixture();
        var ready = ready(f, f.actor());
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                latch.await();
                try { complete(f, ready); return "OK"; }
                catch (BusinessException e) { return e.getErrorCode().name(); }
            });
            var b = executor.submit(() -> {
                latch.await();
                try { service.save(f.club(), ready.id(), f.actor(), new SaveAppointmentsRequest(List.of(), ready.version())); return "OK"; }
                catch (BusinessException e) { return e.getErrorCode().name(); }
            });
            latch.countDown();
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder("OK", "VERSION_CONFLICT");
        }
        assertThat(jdbc.queryForObject("select count(*) from term where club_id = ? and status in ('RUNNING','HANDING_OVER')", Long.class, f.club())).isEqualTo(1L);
    }

    @Test
    void sourceChangesInvalidatePreviewAndResolvedItemsDoNotBlock() {
        var f = fixture();
        var ready = ready(f, f.actor());
        var fund = funds.saveAndFlush(com.clubee.server.modules.finance.entity.Fund.general(f.club()));
        code(() -> complete(f, ready), ErrorCode.VERSION_CONFLICT);
        var refreshed = reader.detail(f.club(), ready.id(), f.actor());
        code(() -> complete(f, refreshed), ErrorCode.HANDOVER_BLOCKED);
        var item = reader.items(f.club(), ready.id(), f.actor(), "FUND", null, 0, 50).content().getFirst();
        confirmations.confirm(f.club(), ready.id(), f.actor(), new HandoverConfirmationRequest(json.readTree(
            "{\"items\":[{\"itemId\":\"" + item.id() + "\",\"version\":" + item.version() + "}]}")), false);
        var confirmed = reader.detail(f.club(), ready.id(), f.actor());
        fund.settle(f.actor(), java.time.Instant.now());
        funds.saveAndFlush(fund);
        code(() -> complete(f, confirmed), ErrorCode.VERSION_CONFLICT);
        var resolved = reader.detail(f.club(), ready.id(), f.actor());
        assertThat(resolved.counts()).containsEntry("resolved", 1).containsEntry("pending", 0);
        assertThat(complete(f, resolved).status()).isEqualTo("COMPLETED");
    }

    @Test
    void concurrentConfirmationCannotLetCompletionUseAnUnconfirmedOrStaleCatalogue() throws Exception {
        var f = fixture();
        funds.saveAndFlush(com.clubee.server.modules.finance.entity.Fund.general(f.club()));
        var pending = ready(f, f.actor());
        var item = reader.items(f.club(), pending.id(), f.actor(), "FUND", null, 0, 50).content().getFirst();
        var confirmation = new HandoverConfirmationRequest(json.readTree(
            "{\"items\":[{\"itemId\":\"" + item.id() + "\",\"version\":" + item.version() + "}]}"));
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                latch.await();
                try { complete(f, pending); return "OK"; }
                catch (BusinessException e) { return e.getErrorCode().name(); }
            });
            var b = executor.submit(() -> {
                latch.await();
                confirmations.confirm(f.club(), pending.id(), f.actor(), confirmation, false);
                return "CONFIRMED";
            });
            latch.countDown();
            assertThat(a.get(30, TimeUnit.SECONDS)).isIn("HANDOVER_BLOCKED", "VERSION_CONFLICT");
            assertThat(b.get(30, TimeUnit.SECONDS)).isEqualTo("CONFIRMED");
        }
        assertThat(terms.findCurrent(f.club()).orElseThrow().id()).isEqualTo(f.from());
        assertThat(complete(f, reader.detail(f.club(), pending.id(), f.actor())).status()).isEqualTo("COMPLETED");
    }

    @Test
    void blocksMissingTemplateAndMissingFutureRoleAdministrator() {
        var f = fixture();
        var ready = ready(f, f.actor());
        var saved = service.save(f.club(), ready.id(), f.actor(), new SaveAppointmentsRequest(List.of(
            new SaveAppointmentsRequest.Row("PRESIDENT", null, f.actor()),
            new SaveAppointmentsRequest.Row("TREASURER", null, f.actor())), ready.version()));
        var treasurer = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.TREASURER).orElseThrow();
        jdbc.update("update org_club_role set archived_at = now() where id = ?", treasurer.getId());
        var missing = reader.detail(f.club(), saved.id(), f.actor());
        assertThat(missing.blockers()).anyMatch(s -> s.contains("Thủ quỹ"));
        code(() -> complete(f, missing), ErrorCode.HANDOVER_BLOCKED);
        var president = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(f.club(), PositionRole.PRESIDENT).orElseThrow();
        var unassigned = roles.saveAndFlush(ClubRole.custom(f.club(), "Quản trị chưa gán", 3, ScopeType.CLUB, "blue", f.actor()));
        jdbc.update("update org_role_permission set role_id = ? where role_id = ? and permission_code = 'ORG-06'", unassigned.getId(), president.getId());
        var missingAdmin = reader.detail(f.club(), saved.id(), f.actor());
        assertThat(missingAdmin.blockers()).anyMatch(s -> s.contains("Sửa role và Gán chức vụ"));
        code(() -> complete(f, missingAdmin), ErrorCode.HANDOVER_BLOCKED);
    }

    @Test
    void rechecksDroppedDepartmentMembershipAndRetainsDepartmentRoleAuthorityInTheNewTerm() {
        var f = fixture();
        var to = preparation.detail(f.club(), f.to(), f.actor());
        preparation.update(f.club(), f.to(), f.actor(), new UpdateTermRequest(null, null, null,
            List.of(new DepartmentPlanEntryRequest(null, f.department(), "Nội dung", "", true)), to.version()));
        var membership = memberships.findByClubIdAndAccountIdAndStatusNot(f.club(), f.actor(), MemberStatus.LEFT).orElseThrow();
        membership.assignMainDepartment(f.department());
        memberships.saveAndFlush(membership);
        var ready = ready(f, f.actor());
        assertThat(ready.blockers()).anyMatch(s -> s.contains("thành viên"));
        code(() -> complete(f, ready), ErrorCode.HANDOVER_BLOCKED);
        to = preparation.detail(f.club(), f.to(), f.actor());
        preparation.update(f.club(), f.to(), f.actor(), new UpdateTermRequest(null, null, null,
            List.of(new DepartmentPlanEntryRequest(null, f.department(), "Nội dung", "", false)), to.version()));
        var saved = service.save(f.club(), ready.id(), f.actor(), new SaveAppointmentsRequest(List.of(
            new SaveAppointmentsRequest.Row("PRESIDENT", null, f.actor()),
            new SaveAppointmentsRequest.Row("DEPARTMENT_HEAD", f.department(), f.actor())), ready.version()));
        var current = reader.detail(f.club(), saved.id(), f.actor());
        assertThat(complete(f, current).status()).isEqualTo("COMPLETED");
        assertThat(positions.findByClubId(f.club()).stream().filter(p -> p.getRole() == PositionRole.DEPARTMENT_HEAD))
            .singleElement().satisfies(p -> {
                assertThat(p.getTermId()).isEqualTo(f.to());
                assertThat(p.getScopeId()).isEqualTo(f.department());
                assertThat(p.getRevokedAt()).isNull();
            });
    }

    private Fixture fixture() {
        var club = UUID.randomUUID();
        var actor = member(club);
        var start = today().minusDays(30);
        var from = terms.startFirstTerm(club, start, actor);
        access.initializeRoles(club);
        access.assignFounder(club, actor, start, from.endOn());
        var department = departments.saveAndFlush(Department.create(club, from.id(), "Nội dung", ""));
        var to = preparation.create(club, actor, new CreateTermRequest("Nhiệm kỳ mới", today().plusDays(30).toString(), today().plusYears(1).toString()));
        return new Fixture(club, actor, from.id(), to.id(), department.getId());
    }

    private UUID member(UUID club) {
        var account = Account.register("completion" + UUID.randomUUID() + "@example.test", "Thành viên thử nghiệm", "unused-test-password-hash");
        account.activate();
        var id = accounts.saveAndFlush(account).getId();
        memberships.saveAndFlush(Membership.of(club, id, MemberStatus.ACTIVE, today().minusDays(30), null, null));
        return id;
    }

    private HandoverDetailResponse ready(Fixture f, UUID president) {
        var started = service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to()));
        service.save(f.club(), started.id(), f.actor(), new SaveAppointmentsRequest(List.of(new SaveAppointmentsRequest.Row("PRESIDENT", null, president)), started.version()));
        return reader.detail(f.club(), started.id(), f.actor());
    }

    private HandoverDetailResponse complete(Fixture f, HandoverDetailResponse handover) {
        return completion.complete(f.club(), handover.id(), f.actor(), request(handover.version()));
    }

    private CompleteHandoverRequest request(long version) {
        return new CompleteHandoverRequest(json.readTree("{\"action\":\"COMPLETE\",\"version\":" + version + "}"));
    }

    private static void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }

    private static LocalDate today() { return LocalDate.now(ClockConfig.ZONE); }
    private record Fixture(UUID club, UUID actor, UUID from, UUID to, UUID department) {}
}
