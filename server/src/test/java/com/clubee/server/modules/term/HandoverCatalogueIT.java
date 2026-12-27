package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.*;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.asset.entity.*;
import com.clubee.server.modules.asset.repository.*;
import com.clubee.server.modules.document.entity.*;
import com.clubee.server.modules.document.repository.ClubDocumentRepository;
import com.clubee.server.modules.event.entity.*;
import com.clubee.server.modules.event.repository.*;
import com.clubee.server.modules.finance.entity.*;
import com.clubee.server.modules.finance.repository.*;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.task.entity.*;
import com.clubee.server.modules.task.repository.TaskRepository;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.dto.*;
import com.clubee.server.modules.term.repository.HandoverRepository;
import com.clubee.server.modules.term.service.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class HandoverCatalogueIT {
    @Autowired HandoverService service;
    @Autowired HandoverReadService reader;
    @Autowired TermPreparationService preparation;
    @Autowired TermHandoverMetadata metadata;
    @Autowired TermExtensionService extensions;
    @Autowired TermApi terms;
    @Autowired HandoverRepository handovers;
    @Autowired AccountRepository accounts;
    @Autowired MembershipRepository memberships;
    @Autowired ClubAccess access;
    @Autowired FundRepository funds;
    @Autowired FinanceTransactionRepository transactions;
    @Autowired AdvanceRepository advances;
    @Autowired EventRepository events;
    @Autowired EventSubcommitteeRepository subcommittees;
    @Autowired TaskRepository tasks;
    @Autowired AssetRepository assets;
    @Autowired AssetLoanRepository loans;
    @Autowired ClubDocumentRepository documents;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired JdbcTemplate jdbc;
    @Autowired HandoverConfirmationService confirmations;
    @Autowired tools.jackson.databind.json.JsonMapper json;
    @Autowired com.clubee.server.modules.org.repository.ClubRoleRepository roles;
    @Autowired com.clubee.server.modules.org.repository.ClubRolePermissionRepository rolePermissions;
    @Autowired com.clubee.server.modules.org.repository.PositionAssignmentRepository positions;

    @Test
    void incomingBoardConfirmsAllKindsWithPersistedSnapshotsAndDeferredEventDecision() {
        var f = fixture();
        var session = start(f);
        var incoming = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        elect(f, session, incoming);
        var before = reader.items(f.club(), session.id(), incoming, null, null, 0, 50).content();
        var rows = before.stream().map(item -> item.event() != null && item.event().needsLeadDecision()
            ? Map.<String, Object>of("itemId", item.id(), "version", item.version(), "eventLead", Map.of("action", "REPLACE", "userId", incoming))
            : entry(item)).toList();
        var detail = confirmations.confirm(f.club(), session.id(), incoming, request(rows, null), false);
        assertThat(detail.counts()).containsEntry("confirmed", 7).containsEntry("pending", 0);
        assertThat(detail.allowedActions()).contains("CONFIRM").doesNotContain("SUBSTITUTE_CONFIRM", "COMPLETE");
        assertThat(detail.actionCounts()).containsEntry("total", 0);
        var after = reader.items(f.club(), session.id(), incoming, null, null, 0, 50).content();
        assertThat(after).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo("CONFIRMED");
            assertThat(item.confirmedBy().id()).isEqualTo(incoming);
            assertThat(item.confirmedAt()).isNotNull();
            assertThat(item.substitute()).isNull();
            assertThat(item.actionRequired()).isFalse();
            assertThat(item.version()).isEqualTo(before.stream().filter(old -> old.id().equals(item.id())).findFirst().orElseThrow().version() + 1);
        });
        var event = one(f, session.id(), "EVENT");
        assertThat(event.eventLead().action()).isEqualTo("REPLACE");
        assertThat(event.eventLead().person().id()).isEqualTo(incoming);
        assertThat(events.findById(f.event().getId()).orElseThrow().getLeadAccountId()).isEqualTo(f.actor());
        jdbc.update("update account set full_name = 'Tên đã đổi' where id = ?", incoming);
        assertThat(one(f, session.id(), "DOCUMENTS").confirmedBy().fullName()).isEqualTo("Người nhận thử");
        var savedEvent = one(f, session.id(), "EVENT");
        confirmations.confirm(f.club(), session.id(), incoming, request(List.of(Map.of("itemId", savedEvent.id(), "version", savedEvent.version(), "eventLead", Map.of("action", "KEEP"))), null), false);
        assertThat(one(f, session.id(), "EVENT").eventLead().action()).isEqualTo("KEEP");
    }

    @Test
    void enforcesMembershipElectionAndCustomTerm04InsteadOfOtherTermPermissions() {
        var f = fixture();
        var manager = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        var incoming = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        var session = start(f);
        elect(f, session, incoming);
        var item = one(f, session.id(), "FUND");
        var body = request(List.of(entry(item)), "Không liên lạc được người cũ");
        code(() -> confirmations.confirm(f.club(), session.id(), manager, body, false), ErrorCode.FORBIDDEN);
        code(() -> confirmations.confirm(f.club(), session.id(), manager, body, true), ErrorCode.FORBIDDEN);
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), body, false), ErrorCode.FORBIDDEN);
        code(() -> confirmations.confirm(f.club(), session.id(), incoming, body, true), ErrorCode.FORBIDDEN);
        code(() -> confirmations.confirm(f.club(), session.id(), UUID.randomUUID(), body, false), ErrorCode.NOT_A_MEMBER);
        grant(f, manager, "TERM-03");
        code(() -> confirmations.confirm(f.club(), session.id(), manager, body, true), ErrorCode.FORBIDDEN);
        grant(f, manager, "TERM-06");
        code(() -> confirmations.confirm(f.club(), session.id(), manager, body, true), ErrorCode.FORBIDDEN);
        grant(f, manager, "TERM-04");
        assertThat(confirmations.confirm(f.club(), session.id(), manager, body, true).counts()).containsEntry("confirmed", 1);
        var remaining = one(f, session.id(), "DOCUMENTS");
        jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), incoming);
        code(() -> confirmations.confirm(f.club(), session.id(), incoming, request(List.of(entry(remaining)), null), false), ErrorCode.FORBIDDEN);
        code(() -> confirmations.confirm(f.club(), UUID.randomUUID(), f.actor(), body, true), ErrorCode.HANDOVER_NOT_FOUND);
        var other = fixture();
        code(() -> confirmations.confirm(other.club(), session.id(), other.actor(), body, true), ErrorCode.HANDOVER_NOT_FOUND);
    }

    @Test
    void reelectedBoardConfirmsDirectlyAndCannotSubstitute() {
        var f = fixture();
        var session = start(f);
        elect(f, session, f.actor());
        var item = one(f, session.id(), "DOCUMENTS");
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item)), "Người cũ vắng mặt"), true), ErrorCode.FORBIDDEN);
        assertThat(confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item)), null), false).counts()).containsEntry("confirmed", 1);
    }

    @Test
    void substitutionRequiresTrimmedReasonAuditsEachItemAndNotifiesAfterCommit() {
        var f = fixture();
        var session = start(f);
        var incoming = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        elect(f, session, incoming);
        var item = one(f, session.id(), "DOCUMENTS");
        for (String reason : List.of("", "    ", "ngắn", "a".repeat(501))) {
            code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item)), reason), true), ErrorCode.VALIDATION);
        }
        var event = one(f, session.id(), "EVENT");
        var result = confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item), entry(event)), "  Người cũ vắng mặt  "), true);
        assertThat(result.counts()).containsEntry("confirmed", 2);
        assertThat(one(f, session.id(), "DOCUMENTS").substitute().reason()).isEqualTo("Người cũ vắng mặt");
        assertThat(one(f, session.id(), "EVENT").eventLead().action()).isEqualTo("KEEP");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'HANDOVER_SUBSTITUTE_CONFIRM' and reason = ?", Long.class, f.club(), "Người cũ vắng mặt")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from notification n join notification_recipient r on r.notification_id = n.id where n.club_id = ? and r.account_id = ? and n.title = ?", Long.class, f.club(), incoming, "2 mục bàn giao được xác nhận thay")).isEqualTo(1);
        jdbc.update("update account set full_name = 'Tên đã đổi' where id = ?", f.actor());
        assertThat(one(f, session.id(), "DOCUMENTS").substitute().by().fullName()).isEqualTo("Thành viên thử");
    }

    @Test
    void rejectsMalformedBatchesAndStrictVersionsWithoutWritingAnyConfirmation() {
        var f = fixture();
        var session = start(f);
        var item = one(f, session.id(), "DOCUMENTS");
        for (Object version : List.of("0", -1, 0.5, true)) {
            code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(Map.of("itemId", item.id(), "version", version)), "Lý do hợp lệ"), true), ErrorCode.VALIDATION);
        }
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item), entry(item)), "Lý do hợp lệ"), true), ErrorCode.VALIDATION);
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item), Map.of("itemId", UUID.randomUUID(), "version", 0)), "Lý do hợp lệ"), true), ErrorCode.VALIDATION);
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(), "Lý do hợp lệ"), true), ErrorCode.VALIDATION);
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(Collections.nCopies(101, entry(item)), "Lý do hợp lệ"), true), ErrorCode.VALIDATION);
        assertThat(one(f, session.id(), "DOCUMENTS").status()).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'HANDOVER_SUBSTITUTE_CONFIRM'", Long.class, f.club())).isZero();
    }

    @Test
    void staleSourceRejectsTheWholeBatchAndChangedConfirmedItemsLoseConfirmation() {
        var f = fixture();
        var session = start(f);
        var doc = one(f, session.id(), "DOCUMENTS");
        var asset = one(f, session.id(), "ASSETS");
        f.document().applyNewVersion(UUID.randomUUID(), "moi.pdf", 100, "application/pdf", f.actor(), "Thành viên thử", Instant.now(), List.of());
        documents.saveAndFlush(f.document());
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(asset), entry(doc)), "Người cũ vắng mặt"), true), ErrorCode.VERSION_CONFLICT);
        assertThat(one(f, session.id(), "ASSETS").status()).isEqualTo("PENDING");
        var latestDoc = one(f, session.id(), "DOCUMENTS");
        confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(asset), entry(latestDoc)), "Người cũ vắng mặt"), true);
        f.asset().update("Đàn đổi tên", AssetCategory.INSTRUMENT, 1000L, "Kho A", f.actor(), "", 4, 1, 0, 0);
        assets.save(f.asset());
        var changed = one(f, session.id(), "ASSETS");
        assertThat(changed.status()).isEqualTo("PENDING");
        assertThat(changed.confirmedBy()).isNull();
        assertThat(changed.substitute()).isNull();
        assertThat(changed.confirmedAt()).isNull();
        assertThat(changed.version()).isEqualTo(asset.version() + 2);
        assertThat(one(f, session.id(), "DOCUMENTS").status()).isEqualTo("CONFIRMED");
        assertThat(one(f, session.id(), "ASSETS")).isEqualTo(changed);
    }

    @Test
    void validatesEventDecisionsAndInvalidatesAnIneligibleReplacement() {
        var f = fixture();
        var session = start(f);
        var incoming = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        var replacement = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.PROBATION);
        elect(f, session, incoming);
        var event = one(f, session.id(), "EVENT");
        var doc = one(f, session.id(), "DOCUMENTS");
        code(() -> confirmations.confirm(f.club(), session.id(), incoming, request(List.of(entry(doc), entry(event)), null), false), ErrorCode.VALIDATION);
        code(() -> confirmations.confirm(f.club(), session.id(), incoming, request(List.of(Map.of("itemId", event.id(), "version", event.version(), "eventLead", Map.of("action", "REPLACE", "userId", UUID.randomUUID()))), null), false), ErrorCode.VALIDATION);
        code(() -> confirmations.confirm(f.club(), session.id(), incoming, request(List.of(Map.of("itemId", doc.id(), "version", doc.version(), "eventLead", Map.of("action", "KEEP"))), null), false), ErrorCode.VALIDATION);
        assertThat(one(f, session.id(), "DOCUMENTS").status()).isEqualTo("PENDING");
        confirmations.confirm(f.club(), session.id(), incoming, request(List.of(Map.of("itemId", event.id(), "version", event.version(), "eventLead", Map.of("action", "REPLACE", "userId", replacement))), null), false);
        jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), replacement);
        var invalidated = one(f, session.id(), "EVENT");
        assertThat(invalidated.status()).isEqualTo("PENDING");
        assertThat(invalidated.eventLead()).isNull();
        assertThat(invalidated.confirmedBy()).isNull();
        assertThat(invalidated.version()).isEqualTo(event.version() + 2);
        var substitute = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        grant(f, substitute, "TERM-04");
        jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), f.actor());
        var withoutLead = reader.items(f.club(), session.id(), incoming, "EVENT", null, 0, 50).content().getFirst();
        assertThat(withoutLead.event().lead()).isNull();
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(withoutLead)), "Người cũ vắng mặt"), true), ErrorCode.FORBIDDEN);
        code(() -> confirmations.confirm(f.club(), session.id(), substitute, request(List.of(entry(withoutLead)), "Người cũ vắng mặt"), true), ErrorCode.ITEM_NOT_CONFIRMABLE);
    }

    @Test
    void rollsBackConfirmationsVersionsAuditAndNotificationsTogether() {
        var f = fixture();
        var session = start(f);
        var incoming = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        elect(f, session, incoming);
        var item = one(f, session.id(), "DOCUMENTS");
        var before = reader.detail(f.club(), session.id(), f.actor()).version();
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).execute(status -> {
            confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(item)), "Người cũ vắng mặt"), true);
            throw new IllegalStateException("Simulated failure after confirmation");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(one(f, session.id(), "DOCUMENTS")).isEqualTo(item);
        assertThat(reader.detail(f.club(), session.id(), f.actor()).version()).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'HANDOVER_SUBSTITUTE_CONFIRM'", Long.class, f.club())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from notification where club_id = ? and title = ?", Long.class, f.club(), "1 mục bàn giao được xác nhận thay")).isZero();
    }

    @Test
    void concurrentSameItemHasOneWinnerWhileDifferentItemsBothSucceed() throws Exception {
        var f = fixture();
        var session = start(f);
        var first = one(f, session.id(), "DOCUMENTS");
        assertThat(race(f, session.id(), first, first)).containsExactlyInAnyOrder("OK", "VERSION_CONFLICT");
        var fund = one(f, session.id(), "FUND");
        var asset = one(f, session.id(), "ASSETS");
        assertThat(race(f, session.id(), fund, asset)).containsExactly("OK", "OK");
        assertThat(reader.detail(f.club(), session.id(), f.actor()).counts()).containsEntry("confirmed", 3);
    }

    @Test
    void resolvedAndConfirmedItemsAndClosedSessionsCannotBeConfirmed() {
        var f = fixture();
        var session = start(f);
        var task = one(f, session.id(), "TASK");
        confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(task)), "Người cũ vắng mặt"), true);
        var confirmed = one(f, session.id(), "TASK");
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(confirmed)), ""), true), ErrorCode.ITEM_NOT_CONFIRMABLE);
        f.task().approve("Đã xong");
        tasks.save(f.task());
        var resolved = one(f, session.id(), "TASK");
        assertThat(resolved.status()).isEqualTo("RESOLVED");
        assertThat(resolved.confirmedBy()).isNull();
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(resolved)), "Lý do hợp lệ"), true), ErrorCode.ITEM_NOT_CONFIRMABLE);
        var doc = one(f, session.id(), "DOCUMENTS");
        jdbc.update("update term_handover set status = 'COMPLETED', completed_at = now(), completed_by = ?, completed_by_name = ? where id = ?",
            f.actor(), "Thành viên thử nghiệm", session.id());
        code(() -> confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(doc)), "Lý do hợp lệ"), true), ErrorCode.HANDOVER_CLOSED);
    }

    @Test
    void eventLeadCandidatesRequireIncomingBoardAndReturnOnlyRosterNamesWithPaging() {
        var f = fixture();
        var session = start(f);
        var incoming = member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ACTIVE);
        member(f.club(), com.clubee.server.modules.member.api.MemberStatus.PROBATION);
        member(f.club(), com.clubee.server.modules.member.api.MemberStatus.ON_LEAVE);
        elect(f, session, incoming);
        code(() -> confirmations.candidates(f.club(), session.id(), f.actor(), null, 0, 50), ErrorCode.FORBIDDEN);
        var candidates = confirmations.candidates(f.club(), session.id(), incoming, null, 0, 2);
        assertThat(candidates.content()).hasSize(2);
        assertThat(candidates.totalElements()).isEqualTo(3);
        assertThat(confirmations.candidates(f.club(), session.id(), incoming, null, 1, 2).content()).hasSize(1);
        assertThat(confirmations.candidates(f.club(), session.id(), incoming, "Không tìm thấy", 0, 50).content()).isEmpty();
    }

    private List<String> race(Fixture f, UUID id, HandoverItemResponse first, HandoverItemResponse second) throws Exception {
        var latch = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs = new ArrayList<java.util.concurrent.Future<String>>();
            for (var item : List.of(first, second)) jobs.add(executor.submit(() -> {
                latch.await();
                try { confirmations.confirm(f.club(), id, f.actor(), request(List.of(entry(item)), "Người cũ vắng mặt"), true); return "OK"; }
                catch (BusinessException error) { return error.getErrorCode().name(); }
            }));
            latch.countDown();
            return List.of(jobs.get(0).get(30, java.util.concurrent.TimeUnit.SECONDS), jobs.get(1).get(30, java.util.concurrent.TimeUnit.SECONDS));
        }
    }

    @Test
    void acceptsExactlyOneHundredItemsAndAdvancesEachItemVersionOnce() {
        var f = fixture();
        for (int i = 0; i < 99; i++) tasks.save(task(f.club(), f.actor(), TaskScopeType.CLUB, null, "Việc bổ sung " + i));
        var session = start(f);
        var before = reader.items(f.club(), session.id(), f.actor(), "TASK", null, 0, 200).content();
        assertThat(before).hasSize(100);
        var saved = confirmations.confirm(f.club(), session.id(), f.actor(), request(before.stream().map(HandoverCatalogueIT::entry).toList(), "Người cũ vắng mặt"), true);
        assertThat(saved.version()).isEqualTo(session.version() + 1);
        assertThat(saved.counts()).containsEntry("confirmed", 100);
        assertThat(reader.items(f.club(), session.id(), f.actor(), "TASK", null, 0, 200).content()).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo("CONFIRMED");
            assertThat(item.version()).isEqualTo(before.stream().filter(old -> old.id().equals(item.id())).findFirst().orElseThrow().version() + 1);
        });
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'HANDOVER_SUBSTITUTE_CONFIRM'", Long.class, f.club())).isEqualTo(100);
    }

    @Test
    void everySourceKindInvalidatesItsConfirmationAndClearsOldMetadata() {
        var f = fixture();
        var session = start(f);
        var before = reader.items(f.club(), session.id(), f.actor(), null, null, 0, 50).content();
        confirmations.confirm(f.club(), session.id(), f.actor(), request(before.stream().map(HandoverCatalogueIT::entry).toList(), "Người cũ vắng mặt"), true);
        var now = Instant.now();
        var today = LocalDate.now(ClockConfig.ZONE);
        transactions.saveAndFlush(FinanceTransaction.income(f.general(), 100, FinanceCategory.SPONSORSHIP, "Khoản thu mới", today, f.actor(), now));
        var advance = advances.findByClubId(f.club()).getFirst();
        var eventFund = funds.findByEventId(f.event().getId()).orElseThrow();
        var disbursement = transactions.saveAndFlush(FinanceTransaction.advanceDisbursement(eventFund, advance, "Chi tạm ứng", f.actor(), today, now));
        advance.disburse(f.actor(), today, disbursement.getId());
        advances.saveAndFlush(advance);
        f.task().start();
        tasks.save(f.task());
        tasks.save(task(f.club(), f.actor(), TaskScopeType.EVENT, f.event().getId(), "Việc sự kiện mới"));
        f.document().applyNewVersion(UUID.randomUUID(), "moi.pdf", 100, "application/pdf", f.actor(), "Thành viên thử", now, List.of());
        documents.saveAndFlush(f.document());
        f.loan().markReturned(f.actor(), now, 1, 0, 0, "Đã trả");
        loans.saveAndFlush(f.loan());
        assertThat(reader.items(f.club(), session.id(), f.actor(), null, null, 0, 50).content()).hasSize(7).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo("PENDING");
            assertThat(item.confirmedBy()).isNull();
            assertThat(item.confirmedAt()).isNull();
            assertThat(item.substitute()).isNull();
            assertThat(item.eventLead()).isNull();
            assertThat(item.version()).isEqualTo(before.stream().filter(old -> old.id().equals(item.id())).findFirst().orElseThrow().version() + 2);
        });
    }

    private void elect(Fixture f, HandoverManagementResponse session, UUID incoming) {
        service.save(f.club(), session.id(), f.actor(), new SaveAppointmentsRequest(List.of(new SaveAppointmentsRequest.Row("PRESIDENT", null, incoming)), session.version()));
    }

    private UUID member(UUID club, com.clubee.server.modules.member.api.MemberStatus status) {
        var account = Account.register("confirm" + UUID.randomUUID() + "@example.test", "Người nhận thử", "unused-test-password-hash");
        account.activate();
        var id = accounts.saveAndFlush(account).getId();
        memberships.saveAndFlush(Membership.of(club, id, status, LocalDate.now(ClockConfig.ZONE), null, null));
        return id;
    }

    private void grant(Fixture f, UUID person, String permission) {
        var role = roles.saveAndFlush(com.clubee.server.modules.org.entity.ClubRole.custom(f.club(), "Quyền " + permission, 2,
            com.clubee.server.modules.org.entity.ScopeType.CLUB, "blue", f.actor()));
        rolePermissions.save(com.clubee.server.modules.org.entity.ClubRolePermission.of(role.getId(), permission));
        positions.saveAndFlush(com.clubee.server.modules.org.entity.PositionAssignment.assigned(f.club(), person, role,
            f.club(), LocalDate.now(ClockConfig.ZONE), terms.findCurrent(f.club()).orElseThrow().endOn(), f.actor(), f.from(), null));
    }

    private static Map<String, Object> entry(HandoverItemResponse item) {
        return Map.of("itemId", item.id(), "version", item.version());
    }

    private HandoverConfirmationRequest request(List<? extends Map<String, ?>> rows, String reason) {
        var body = new LinkedHashMap<String, Object>();
        body.put("items", rows);
        if (reason != null) body.put("reason", reason);
        return new HandoverConfirmationRequest(json.valueToTree(body));
    }

    @Test
    void createsSixKindsWithTransferBalancesAndRelatedEventTasksWithoutDuplication() {
        var f = fixture();
        var session = start(f);
        var rows = reader.items(f.club(), session.id(), f.actor(), null, null, 0, 50);
        assertThat(rows.content()).extracting(HandoverItemResponse::kind).containsExactly(
            HandoverItemKind.FUND, HandoverItemKind.FUND, HandoverItemKind.ADVANCE, HandoverItemKind.EVENT,
            HandoverItemKind.TASK, HandoverItemKind.DOCUMENTS, HandoverItemKind.ASSETS);
        assertThat(rows.content().getFirst().fund()).satisfies(info -> {
            assertThat(info.balance()).isEqualTo(8000);
            assertThat(info.pendingCount()).isEqualTo(1);
        });
        assertThat(rows.content().get(1).fund().balance()).isEqualTo(2000);
        assertThat(one(f, session.id(), "ADVANCE").advance().outstanding()).isEqualTo(500);
        assertThat(one(f, session.id(), "EVENT").event()).satisfies(info -> {
            assertThat(info.openTaskCount()).isEqualTo(2);
            assertThat(info.lead().id()).isEqualTo(f.actor());
            assertThat(info.needsLeadDecision()).isTrue();
        });
        assertThat(one(f, session.id(), "DOCUMENTS").documents().count()).isEqualTo(1);
        assertThat(one(f, session.id(), "ASSETS").assets().onLoan()).hasSize(1);
        var detail = reader.detail(f.club(), session.id(), f.actor());
        assertThat(detail.counts()).containsEntry("total", 7).containsEntry("pending", 7);
        assertThat(detail.completionPreview()).isNotNull();
        assertThat(detail.allowedActions()).contains("SUBSTITUTE_CONFIRM", "COMPLETE").doesNotContain("CONFIRM");
        assertThat(rows.content()).allSatisfy(item -> {
            assertThat(item.allowedActions()).containsExactly("SUBSTITUTE_CONFIRM");
            assertThat(item.actionRequired()).isFalse();
        });
        assertThat(reader.detail(f.club(), session.id(), f.actor())).isEqualTo(detail);
        assertThat(reader.items(f.club(), session.id(), f.actor(), null, null, 0, 50)).isEqualTo(rows);
        var term = metadata.detail(f.club(), f.actor(), extensions.detail(f.club(), f.from(), f.actor()));
        assertThat(term.handoverId()).isEqualTo(session.id());
        assertThat(term.handoverProgress()).isEqualTo(Map.of("pending", 7, "confirmed", 0));
        assertThat(term.allowedActions()).contains("VIEW_HANDOVER", "EDIT_APPOINTMENTS").doesNotContain("VIEW_DETAILS", "EXTEND");
    }

    @Test
    void detectsDocumentFileAndAssetChangesWhenCountsStayTheSame() {
        var f = fixture();
        var session = start(f);
        var doc = one(f, session.id(), "DOCUMENTS");
        var asset = one(f, session.id(), "ASSETS");
        f.document().applyNewVersion(UUID.randomUUID(), "ban-moi.pdf", 100, "application/pdf", f.actor(), "Thành viên thử", Instant.now(), List.of());
        documents.saveAndFlush(f.document());
        var changedDoc = one(f, session.id(), "DOCUMENTS");
        assertThat(changedDoc.id()).isEqualTo(doc.id());
        assertThat(changedDoc.documents().count()).isEqualTo(doc.documents().count());
        assertThat(changedDoc.version()).isEqualTo(doc.version() + 1);
        f.asset().update("Đàn mới", AssetCategory.INSTRUMENT, 1000L, "Kho B", f.actor(), "", 4, 1, 0, 0);
        assets.save(f.asset());
        var changedAsset = one(f, session.id(), "ASSETS");
        assertThat(changedAsset.assets().assetCount()).isEqualTo(asset.assets().assetCount());
        assertThat(changedAsset.id()).isEqualTo(asset.id());
        assertThat(changedAsset.version()).isEqualTo(asset.version() + 1);
        assertThat(one(f, session.id(), "ASSETS")).isEqualTo(changedAsset);
        f.loan().markReturned(f.actor(), Instant.now(), 1, 0, 0, "Đã trả");
        loans.saveAndFlush(f.loan());
        var replacement = AssetLoan.request(f.club(), f.asset().getId(), "Đàn mới", f.actor(), "Thành viên thử", 1, "Tập luyện",
            LocalDate.now(ClockConfig.ZONE), LocalDate.now(ClockConfig.ZONE).plusDays(5), Instant.now());
        replacement.approve(f.actor(), Instant.now());
        loans.saveAndFlush(replacement);
        var changedLoan = one(f, session.id(), "ASSETS");
        assertThat(changedLoan.assets().onLoan()).singleElement().satisfies(loan -> assertThat(loan.loanId()).isEqualTo(replacement.getId()));
        assertThat(changedLoan.version()).isEqualTo(changedAsset.version() + 1);
    }

    @Test
    void resolvesFinishedTasksAndCancelledEventsWhileKeepingTheirFinancialObligations() {
        var f = fixture();
        var session = start(f);
        var task = one(f, session.id(), "TASK");
        f.task().approve("Đã hoàn thành");
        tasks.save(f.task());
        var resolved = one(f, session.id(), "TASK");
        assertThat(resolved.id()).isEqualTo(task.id());
        assertThat(resolved.status()).isEqualTo("RESOLVED");
        assertThat(resolved.version()).isEqualTo(task.version() + 1);
        f.event().cancel("Dừng hoạt động");
        events.saveAndFlush(f.event());
        assertThat(one(f, session.id(), "EVENT").status()).isEqualTo("RESOLVED");
        assertThat(reader.items(f.club(), session.id(), f.actor(), "FUND", "PENDING", 0, 50).totalElements()).isEqualTo(2);
        assertThat(one(f, session.id(), "ADVANCE").status()).isEqualTo("PENDING");
        var detail = reader.detail(f.club(), session.id(), f.actor());
        assertThat(detail.counts()).containsEntry("resolved", 2).containsEntry("pending", 5);
    }

    @Test
    void restoresTheSameEventItemWhenARejectedDraftIsSubmittedAgain() {
        var f = fixture();
        var now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var event = events.saveAndFlush(Event.create(f.club(), "CLB thử", "Đề xuất bổ sung", "", now.plusSeconds(86400), now.plusSeconds(172800),
            EventFormat.OFFLINE, "Hội trường", null, 50, null, false, false, EventStatus.PENDING_APPROVAL, f.actor(), null, null));
        var session = start(f);
        var initial = reader.items(f.club(), session.id(), f.actor(), "EVENT", null, 0, 50).content().stream()
            .filter(item -> item.title().equals("Đề xuất bổ sung")).findFirst().orElseThrow();
        confirmations.confirm(f.club(), session.id(), f.actor(), request(List.of(entry(initial)), "Người cũ vắng mặt"), true);
        event.reject(f.actor(), "Cần bổ sung thông tin");
        event = events.saveAndFlush(event);
        var resolved = reader.items(f.club(), session.id(), f.actor(), "EVENT", "RESOLVED", 0, 50).content().getFirst();
        assertThat(resolved.id()).isEqualTo(initial.id());
        assertThat(resolved.confirmedBy()).isNull();
        event.submit();
        events.saveAndFlush(event);
        var restored = reader.items(f.club(), session.id(), f.actor(), "EVENT", "PENDING", 0, 50).content().stream()
            .filter(item -> item.id().equals(initial.id())).findFirst().orElseThrow();
        assertThat(restored.version()).isEqualTo(resolved.version() + 1);
        assertThat(restored.substitute()).isNull();
    }

    @Test
    void detectsReplacementPendingTransactionEvenWhenCountAndBalanceDoNotChange() {
        var f = fixture();
        var session = start(f);
        var before = reader.items(f.club(), session.id(), f.actor(), "FUND", null, 0, 50).content().getFirst();
        f.pending().reject(f.actor(), "Không sử dụng", Instant.now());
        transactions.saveAndFlush(f.pending());
        transactions.saveAndFlush(FinanceTransaction.expenseProposal(f.general(), 100, FinanceCategory.EQUIPMENT,
            "Khoản chờ mới", f.actor(), LocalDate.now(ClockConfig.ZONE), Instant.now()));
        var after = reader.items(f.club(), session.id(), f.actor(), "FUND", null, 0, 50).content().getFirst();
        assertThat(after.fund()).isEqualTo(before.fund());
        assertThat(after.version()).isEqualTo(before.version() + 1);
    }

    @Test
    void followsDisbursementPartialSettlementAndResolvedAdvancesAndFunds() {
        var f = fixture();
        var session = start(f);
        var advance = advances.findByClubId(f.club()).getFirst();
        var eventFund = funds.findByEventId(f.event().getId()).orElseThrow();
        var today = LocalDate.now(ClockConfig.ZONE);
        var now = Instant.now();
        var disbursement = transactions.saveAndFlush(FinanceTransaction.advanceDisbursement(eventFund, advance, "Chi tạm ứng", f.actor(), today, now));
        advance.disburse(f.actor(), today, disbursement.getId());
        advance = advances.saveAndFlush(advance);
        var disbursed = one(f, session.id(), "ADVANCE");
        assertThat(disbursed.advance().status()).isEqualTo("DISBURSED");
        assertThat(disbursed.advance().outstanding()).isEqualTo(500);
        advance.lineSubmitted();
        advance.lineConfirmed(200);
        advance = advances.saveAndFlush(advance);
        assertThat(one(f, session.id(), "ADVANCE").advance()).satisfies(info -> {
            assertThat(info.status()).isEqualTo("PARTIALLY_SETTLED");
            assertThat(info.outstanding()).isEqualTo(300);
        });
        advance.lineSubmitted();
        advance.lineConfirmed(300);
        advance.close(AdvanceClosureKind.EXACT, 0, null, f.actor(), now);
        advances.saveAndFlush(advance);
        var resolved = one(f, session.id(), "ADVANCE");
        assertThat(resolved.id()).isEqualTo(disbursed.id());
        assertThat(resolved.status()).isEqualTo("RESOLVED");
        transactions.saveAndFlush(FinanceTransaction.transfer(eventFund, f.general(), 1500, "Quyết toán quỹ", f.actor(), today, now));
        eventFund.settle(f.actor(), now);
        funds.saveAndFlush(eventFund);
        assertThat(reader.items(f.club(), session.id(), f.actor(), "FUND", "RESOLVED", 0, 50).content()).hasSize(1);
    }

    @Test
    void paginatesFiftyItemsAndKeepsGlobalCountsIndependentOfFilters() {
        var f = fixture();
        for (int i = 0; i < 50; i++) tasks.save(task(f.club(), f.actor(), TaskScopeType.CLUB, null, "Việc " + i));
        var session = start(f);
        var page = reader.items(f.club(), session.id(), f.actor(), "TASK", "PENDING", 0, 50);
        var last = reader.items(f.club(), session.id(), f.actor(), "TASK", "PENDING", 1, 50);
        assertThat(page.content()).hasSize(50);
        assertThat(last.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(51);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(last.content()).doesNotContainAnyElementsOf(page.content());
        assertThat(reader.items(f.club(), session.id(), f.actor(), "TASK", "PENDING", 20, 50).content()).isEmpty();
        assertThat(reader.detail(f.club(), session.id(), f.actor()).counts()).containsEntry("total", 57);
        code(() -> reader.items(f.club(), session.id(), f.actor(), "UNKNOWN", null, 0, 50), ErrorCode.VALIDATION);
        code(() -> reader.items(f.club(), session.id(), f.actor(), null, "UNKNOWN", 0, 50), ErrorCode.VALIDATION);
        code(() -> reader.items(f.club(), session.id(), f.actor(), null, null, -1, 50), ErrorCode.VALIDATION);
        code(() -> reader.items(f.club(), session.id(), f.actor(), null, null, 0, 201), ErrorCode.VALIDATION);
        code(() -> reader.items(f.club(), session.id(), UUID.randomUUID(), null, null, 0, 50), ErrorCode.NOT_A_MEMBER);
        var other = fixture();
        code(() -> reader.items(other.club(), session.id(), other.actor(), null, null, 0, 50), ErrorCode.HANDOVER_NOT_FOUND);
    }

    @Test
    void rollbackRestoresTermSessionCatalogueAndAuditTogether() {
        var f = fixture();
        var tx = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            var session = start(f);
            assertThat(reader.items(f.club(), session.id(), f.actor(), null, null, 0, 50).totalElements()).isEqualTo(7);
            throw new IllegalStateException("Simulated failure after catalogue creation");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(terms.findCurrent(f.club()).orElseThrow().status()).isEqualTo(TermStatus.RUNNING);
        assertThat(handovers.findByClubIdOrderByCreatedAtDesc(f.club())).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from term_handover_item where club_id = ?", Long.class, f.club())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'HANDOVER_START'", Long.class, f.club())).isZero();
        assertThat(start(f).status()).isEqualTo("OPEN");
    }

    private HandoverManagementResponse start(Fixture f) {
        return service.start(f.club(), f.actor(), new StartHandoverRequest(f.from(), f.to()));
    }

    private HandoverItemResponse one(Fixture f, UUID session, String kind) {
        return reader.items(f.club(), session, f.actor(), kind, null, 0, 50).content().getFirst();
    }

    private Fixture fixture() {
        UUID club = UUID.randomUUID();
        var account = Account.register("catalogue" + UUID.randomUUID() + "@example.test", "Thành viên thử", "unused-test-password-hash");
        account.activate();
        UUID actor = accounts.saveAndFlush(account).getId();
        var today = LocalDate.now(ClockConfig.ZONE);
        var now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        memberships.saveAndFlush(Membership.founder(club, actor, today));
        var current = terms.startFirstTerm(club, today, actor);
        access.initializeRoles(club);
        access.assignFounder(club, actor, today, current.endOn());
        var next = preparation.create(club, actor, new CreateTermRequest("Nhiệm kỳ kế tiếp", today.plusYears(1).toString(), today.plusYears(2).toString()));
        var event = events.saveAndFlush(Event.create(club, "CLB thử", "Sự kiện thử", "", now.plusSeconds(86400), now.plusSeconds(172800),
            EventFormat.OFFLINE, "Hội trường", null, 50, null, false, false, EventStatus.APPROVED, actor, actor, actor));
        var sub = subcommittees.save(EventSubcommittee.create(event.getId(), club, "Nội dung", "", null));
        var general = funds.saveAndFlush(Fund.general(club));
        var eventFund = funds.saveAndFlush(Fund.event(club, event.getId()));
        transactions.saveAndFlush(FinanceTransaction.income(general, 10000, FinanceCategory.SPONSORSHIP, "Thu thử", today, actor, now));
        transactions.saveAndFlush(FinanceTransaction.transfer(general, eventFund, 2000, "Chuyển thử", actor, today, now));
        var pending = transactions.saveAndFlush(FinanceTransaction.expenseProposal(general, 100, FinanceCategory.EQUIPMENT, "Chi thử", actor, today, now));
        var advance = Advance.propose(eventFund, actor, 500, "Ứng thử", FinanceCategory.EQUIPMENT, today.plusDays(5));
        advance.approve(actor, now);
        advances.saveAndFlush(advance);
        var task = tasks.save(task(club, actor, TaskScopeType.CLUB, null, "Công việc CLB"));
        tasks.save(task(club, actor, TaskScopeType.EVENT, event.getId(), "Việc sự kiện"));
        tasks.save(task(club, actor, TaskScopeType.SUBCOMMITTEE, sub.getId(), "Việc tiểu ban"));
        var asset = assets.save(Asset.create(club, "Đàn thử", AssetCategory.INSTRUMENT, 1000L, "Kho A", actor, "", 4, 1, 0, 0, actor));
        var loan = AssetLoan.request(club, asset.getId(), asset.getName(), actor, "Thành viên thử", 1, "Tập luyện", today, today.plusDays(5), now);
        loan.approve(actor, now);
        loan = loans.saveAndFlush(loan);
        var document = ClubDocument.create(club, "Tài liệu thử", "", DocumentOwnerType.CLUB, null, "CLB thử", current.id(), current.name(),
            DocumentVisibility.BOARD, actor, "Thành viên thử", UUID.randomUUID(), "tai-lieu.pdf", 100, "application/pdf", now, List.of());
        document.hide(actor, "Thành viên thử", "Lưu nội bộ", now);
        document = documents.saveAndFlush(document);
        return new Fixture(club, actor, current.id(), next.id(), general, event, task, asset, loan, document, pending);
    }

    private static Task task(UUID club, UUID actor, TaskScopeType scope, UUID scopeId, String title) {
        var now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        return Task.create(club, "CLB thử", scope, scopeId, title, "", actor, actor, now.minusSeconds(3600), now.plusSeconds(86400), TaskPriority.MEDIUM);
    }

    private static void code(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
            error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }

    private record Fixture(UUID club, UUID actor, UUID from, UUID to, Fund general, Event event, Task task,
        Asset asset, AssetLoan loan, ClubDocument document, FinanceTransaction pending) {
    }
}
