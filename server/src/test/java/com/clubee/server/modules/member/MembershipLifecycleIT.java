package com.clubee.server.modules.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.event.entity.*;
import com.clubee.server.modules.event.repository.*;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.org.dto.*;
import com.clubee.server.modules.org.service.*;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.entity.*;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class MembershipLifecycleIT {
    @LocalServerPort int port;
    @Autowired AccountRepository accounts;
    @Autowired MembershipRepository memberships;
    @Autowired ClubAccess access;
    @Autowired TermApi terms;
    @Autowired EventRepository events;
    @Autowired EventSubcommitteeRepository subs;
    @Autowired EventStaffRepository staff;
    @Autowired EventPositionRecorder recorder;
    @Autowired RoleManagementService roles;
    @Autowired PositionService positions;
    @Autowired ScopedPermissionQuery permissions;
    @Autowired HandoverRepository handovers;
    @Autowired com.clubee.server.modules.term.repository.TermRepository termRecords;
    @Autowired com.clubee.server.modules.task.repository.TaskRepository tasks;
    @Autowired com.clubee.server.modules.asset.repository.AssetRepository assets;
    @Autowired com.clubee.server.modules.asset.repository.AssetLoanRepository loans;
    @Autowired com.clubee.server.modules.finance.repository.FundRepository funds;
    @Autowired com.clubee.server.modules.finance.repository.AdvanceRepository advances;
    @Autowired PasswordEncoder encoder;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;
    @MockitoSpyBean AuditTrail audit;

    @Test
    void requestApprovalAndSelfReturnEndCustomAssignmentsPermanently() throws Exception {
        var f = fixture();
        var eventRole = role(f, "EVENT");
        var subRole = role(f, "SUBCOMMITTEE");
        var today = LocalDate.now(clock);
        var active = assign(f, eventRole, f.event(), today, today.plusDays(10));
        positions.revoke(f.club(), f.board().id(), active.id(), new RevokePositionRequest("Đã lên lịch thu hồi", today.plusDays(5), active.version()));
        var future = assign(f, eventRole, f.event(), today.plusDays(12), today.plusDays(20));
        var sub = assign(f, subRole, f.sub(), today, today.plusDays(10));
        var anotherClub = fixtureFor(f.board(), f.person());
        var otherRole = role(anotherClub, "EVENT");
        assign(anotherClub, otherRole, anotherClub.event(), today, today.plusDays(10));
        var member = signedIn(f.person());
        var board = signedIn(f.board());
        var before = member.call("GET", f.base() + "/my-membership", null, 200);
        var created = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ để đi thực tập"), 201);
        var request = created.path("leaveRequest");
        assertThat(created.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(created.path("allowedActions")).anySatisfy(action -> assertThat(action.asString()).isEqualTo("RESIGN"));
        member.error("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Gửi yêu cầu lần nữa"), 409, "LEAVE_REQUEST_EXISTS");
        var listing = board.call("GET", f.base() + "/leave-requests", null, 200);
        assertThat(listing.path("content").get(0).path("actionRequired").asBoolean()).isTrue();
        var decision = Map.of("action", "APPROVE", "version", request.path("version").asLong());
        board.call("POST", f.base() + "/leave-requests/" + request.path("id").asString() + "/decision", decision, 200);
        var paused = member.call("GET", f.base() + "/my-membership", null, 200);
        assertThat(paused.path("status").asString()).isEqualTo("ON_LEAVE");
        assertThat(paused.path("joinedOn")).isEqualTo(before.path("joinedOn"));
        for (var id : List.of(active.id(), future.id(), sub.id())) {
            assertThat(jdbc.queryForObject("select revoked_on < start_on or revoked_on < ? from position_assignment where id = ?",
                Boolean.class, today, id)).isTrue();
        }
        assertThat(permissions.permissionsOf(f.club(), f.person().id(), "EVENT", f.event()).roleIdsByPermission()).doesNotContainKey("TASK-01");
        var returned = member.call("POST", f.base() + "/my-membership/transitions",
            Map.of("action", "RETURN", "version", paused.path("version").asLong()), 200);
        assertThat(returned.path("membershipId")).isEqualTo(before.path("membershipId"));
        assertThat(returned.path("joinedOn")).isEqualTo(before.path("joinedOn"));
        assertThat(returned.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(permissions.permissionsOf(f.club(), f.person().id(), "SUBCOMMITTEE", f.sub()).roleIdsByPermission()).doesNotContainKey("TASK-01");
        assertThat(permissions.permissionsOf(anotherClub.club(), f.person().id(), "EVENT", anotherClub.event()).roleIdsByPermission()).containsKey("TASK-01");
        var detail = board.call("GET", f.base() + "/members/" + f.person().membership(), null, 200);
        assertThat(detail.path("history").size()).isEqualTo(2);
        assertThat(detail.path("history").get(0).path("toStatus").asString()).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select count(*) from notification where club_id = ? and category = 'MEMBERSHIP'",
            Long.class, f.club())).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where club_id = ? and action = 'CHANGE_MEMBER_STATUS'",
            Long.class, f.club())).isEqualTo(2);
    }

    @Test
    void directLeaveClosesPendingRequestAndBoardCanReturnMember() throws Exception {
        var f = fixture();
        var board = signedIn(f.board());
        var member = signedIn(f.person());
        var created = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ vì công việc"), 201);
        var path = f.base() + "/members/" + f.person().membership() + "/transitions";
        var body = Map.of("action", "PUT_ON_LEAVE", "reason", "Đồng ý cho tạm nghỉ", "version", created.path("version").asLong());
        var paused = board.call("POST", path, body, 200);
        assertThat(member.call("GET", f.base() + "/my-membership", null, 200).path("leaveRequest").path("status").asString()).isEqualTo("APPROVED");
        board.error("POST", path, body, 409, "VERSION_CONFLICT");
        board.call("POST", path, Map.of("action", "RETURN", "reason", "Quay lại sinh hoạt", "version", paused.path("version").asLong()), 200);
        assertThat(jdbc.queryForObject("select count(*) from notification where club_id = ? and category = 'MEMBERSHIP'", Long.class, f.club())).isEqualTo(1);
        var visible = member.call("GET", f.base() + "/members/" + f.board().membership(), null, 200);
        assertThat(visible.path("contact").isNull()).isTrue();
        assertThat(visible.path("history").isNull()).isTrue();
        assertThat(visible.path("pastMemberships").isNull()).isTrue();
    }

    @Test
    void removalEndsCustomAssignmentsWithoutLeavingThemInTheBacklog() throws Exception {
        var f = fixture();
        var today = LocalDate.now(clock);
        var event = assign(f, role(f, "EVENT"), f.event(), today, today.plusDays(10));
        var sub = assign(f, role(f, "SUBCOMMITTEE"), f.sub(), today.plusDays(2), today.plusDays(10));
        var mine = signedIn(f.person()).call("GET", f.base() + "/my-membership", null, 200);
        var titles = new ArrayList<String>();
        mine.path("resignBlockers").forEach(blocker -> titles.add(blocker.path("title").asString()));
        assertThat(titles).containsExactlyInAnyOrder("Điều phối EVENT", "Điều phối SUBCOMMITTEE");

        signedIn(f.board()).call("POST", f.base() + "/members/" + f.person().membership() + "/transitions",
            Map.of("action", "REMOVE", "version", mine.path("version").asLong(), "reason", "Vắng nhiều buổi không báo"), 200);

        for (var id : List.of(event.id(), sub.id())) {
            assertThat(jdbc.queryForObject("select revoked_at is not null from position_assignment where id = ?", Boolean.class, id)).isTrue();
        }
        assertThat(jdbc.queryForObject("select count(*) from member_backlog_item where club_id = ?", Long.class, f.club())).isZero();
        assertThat(jdbc.queryForObject("select lead_account_id from club_event where id = ?", UUID.class, f.event())).isEqualTo(f.board().id());
    }

    @Test
    void rejectionWithdrawalAndResubmissionPreserveMembershipVersion() throws Exception {
        var f = fixture();
        var board = signedIn(f.board());
        var member = signedIn(f.person());
        var first = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ học tập xa"), 201);
        var request = first.path("leaveRequest");
        var decisionPath = f.base() + "/leave-requests/" + request.path("id").asString() + "/decision";
        board.error("POST", decisionPath, Map.of("action", "REJECT", "version", request.path("version").asLong(), "note", "ngắn"), 400, "VALIDATION");
        board.call("POST", decisionPath, Map.of("action", "REJECT", "version", request.path("version").asLong(), "note", "Cần sắp xếp lịch trước"), 200);
        var next = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Đã sắp xếp lịch học"), 201).path("leaveRequest");
        var withdrawal = f.base() + "/my-membership/leave-requests/" + next.path("id").asString() + "/withdrawal";
        member.call("POST", withdrawal, Map.of("version", next.path("version").asLong()), 200);
        member.error("POST", withdrawal, Map.of("version", next.path("version").asLong()), 409, "VERSION_CONFLICT");
        var closed = member.call("GET", f.base() + "/my-membership", null, 200).path("leaveRequest");
        member.error("POST", withdrawal, Map.of("version", closed.path("version").asLong()), 422, "REQUEST_CLOSED");
        assertThat(member.call("GET", f.base() + "/my-membership", null, 200).path("version")).isEqualTo(first.path("version"));
        assertThat(board.call("GET", f.base() + "/leave-requests?status=DECIDED&size=1", null, 200).path("totalElements").asInt()).isEqualTo(2);
    }

    @Test
    void rechecksFutureStandingPositionsAndOpenAppointmentsAtApproval() throws Exception {
        var f = fixture();
        var member = signedIn(f.person());
        var board = signedIn(f.board());
        var request = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ dài ngày"), 201).path("leaveRequest");
        var role = roles.create(f.club(), f.board().id(), new CreateRoleRequest("Cố vấn", "blue", 5, "CLUB", List.of("MEM-01")));
        var today = LocalDate.now(clock);
        var position = positions.assign(f.club(), f.board().id(), new CreatePositionRequest(f.person().id(), "CUSTOM", role.id(),
            f.club(), today.plusDays(2), today.plusDays(10)));
        var decisionPath = f.base() + "/leave-requests/" + request.path("id").asString() + "/decision";
        var decision = Map.of("action", "APPROVE", "version", request.path("version").asLong());
        board.error("POST", decisionPath, decision, 422, "HOLDS_STANDING_POSITION");
        assertThat(member.call("GET", f.base() + "/my-membership", null, 200).path("leaveRequest").path("status").asString()).isEqualTo("PENDING");
        positions.revoke(f.club(), f.board().id(), position.id(), new RevokePositionRequest("Hủy phân công tương lai", today, position.version()));
        var next = termRecords.saveAndFlush(Term.of(f.club(), "Nhiệm kỳ kế tiếp", today.plusYears(1), today.plusYears(2),
            com.clubee.server.modules.term.api.TermStatus.PREPARING, f.board().id()));
        var handover = Handover.start(f.club(), f.term(), next.getId(), new com.clubee.server.modules.account.api.PersonName(f.board().id(), "Người quản lý"));
        handover.replaceAppointments(List.of(new ElectedAppointment(UUID.randomUUID(), "PRESIDENT", null, f.person().id())));
        handover = handovers.saveAndFlush(handover);
        board.error("POST", decisionPath, decision, 422, "HANDOVER_APPOINTEE");
        handover.replaceAppointments(List.of());
        handovers.saveAndFlush(handover);
        board.call("POST", decisionPath, decision, 200);
    }

    @Test
    void rejectsUnauthorizedCrossClubUnsupportedAndInvalidRequests() throws Exception {
        var f = fixture();
        var member = signedIn(f.person());
        var board = signedIn(f.board());
        var path = f.base() + "/members/" + f.person().membership() + "/transitions";
        member.error("GET", f.base() + "/leave-requests", null, 403, "FORBIDDEN");
        new Browser().error("GET", f.base() + "/my-membership", null, 401, "UNAUTHENTICATED");
        board.error("POST", f.base() + "/members/" + f.board().membership() + "/transitions",
            Map.of("action", "PUT_ON_LEAVE", "version", 0, "reason", "Tự chuyển tạm nghỉ"), 422, "SELF_TRANSITION");
        board.error("POST", path, Map.of("action", "ARCHIVE", "version", 0, "reason", "Thao tác ngoài phạm vi"), 400, "VALIDATION");
        member.error("POST", f.base() + "/my-membership/transitions", Map.of("action", "RESIGN", "version", 0), 400, "VALIDATION");
        member.error("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "abc"), 400, "VALIDATION");
        var other = fixture();
        board.error("GET", f.base() + "/members/" + other.person().membership(), null, 404, "MEMBER_NOT_FOUND");
        member.error("GET", other.base() + "/my-membership", null, 403, "NOT_A_MEMBER");
        jdbc.update("update membership set status = 'PENDING', joined_on = null where id = ?", other.person().membership());
        signedIn(other.board()).error("GET", other.base() + "/members/" + other.person().membership(), null, 404, "MEMBER_NOT_FOUND");
        var denied = member.send("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Thiếu mã bảo vệ CSRF"), false);
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(json.readTree(denied.body()).path("code").asString()).isEqualTo("CSRF");
        assertThat(jdbc.queryForObject("select count(*) from leave_request where club_id = ?", Long.class, f.club())).isZero();
    }

    @Test
    void auditFailureRollsBackStatusAssignmentsRequestHistoryAndNotifications() throws Exception {
        var f = fixture();
        var custom = role(f, "EVENT");
        var today = LocalDate.now(clock);
        var position = assign(f, custom, f.event(), today, today.plusDays(10));
        var member = signedIn(f.person());
        var board = signedIn(f.board());
        var request = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ đi thực tập"), 201).path("leaveRequest");
        var beforeNotices = jdbc.queryForObject("select count(*) from notification where club_id = ?", Long.class, f.club());
        AuditTrail target = AopTestUtils.getUltimateTargetObject(audit);
        doAnswer(call -> {
            if (((AuditRecord) call.getArgument(0)).action().equals("CHANGE_MEMBER_STATUS")) throw new IllegalStateException("Synthetic audit failure");
            return call.callRealMethod();
        }).when(target).record(any());
        board.call("POST", f.base() + "/leave-requests/" + request.path("id").asString() + "/decision",
            Map.of("action", "APPROVE", "version", request.path("version").asLong()), 500);
        assertThat(jdbc.queryForObject("select status from membership where id = ?", String.class, f.person().membership())).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select revoked_at is null from position_assignment where id = ?", Boolean.class, position.id())).isTrue();
        assertThat(jdbc.queryForObject("select status from leave_request where club_id = ?", String.class, f.club())).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select count(*) from membership_status_change where club_id = ?", Long.class, f.club())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from notification where club_id = ?", Long.class, f.club())).isEqualTo(beforeNotices);
    }

    @Test
    void concurrentRequestCreationAndApprovalWithdrawalHaveOneWinner() throws Exception {
        var f = fixture();
        var memberA = signedIn(f.person());
        var memberB = signedIn(f.person());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var gate = new CountDownLatch(1);
            var first = executor.submit(() -> { gate.await(); return memberA.send("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ đi học xa"), true); });
            var second = executor.submit(() -> { gate.await(); return memberB.send("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ đi học xa"), true); });
            gate.countDown();
            assertThat(List.of(first.get().statusCode(), second.get().statusCode())).containsExactlyInAnyOrder(201, 409);
        }
        var request = memberA.call("GET", f.base() + "/my-membership", null, 200).path("leaveRequest");
        var board = signedIn(f.board());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var gate = new CountDownLatch(1);
            var approval = executor.submit(() -> { gate.await(); return board.send("POST", f.base() + "/leave-requests/" + request.path("id").asString() + "/decision",
                Map.of("action", "APPROVE", "version", request.path("version").asLong()), true); });
            var withdrawal = executor.submit(() -> { gate.await(); return memberA.send("POST", f.base() + "/my-membership/leave-requests/" + request.path("id").asString() + "/withdrawal",
                Map.of("version", request.path("version").asLong()), true); });
            gate.countDown();
            assertThat(List.of(approval.get().statusCode(), withdrawal.get().statusCode())).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(jdbc.queryForObject("select count(*) from leave_request where club_id = ?", Long.class, f.club())).isEqualTo(1);
        var finalStatus = memberA.call("GET", f.base() + "/my-membership", null, 200);
        assertThat(finalStatus.path("leaveRequest").path("status").asString()).isIn("APPROVED", "WITHDRAWN");
    }

    @Test
    void checksAuthoritySelfDecisionAndIneligibleStatus() throws Exception {
        var f = fixture();
        var member = signedIn(f.person());
        var pending = member.call("POST", f.base() + "/my-membership/leave-requests", Map.of("reason", "Tạm nghỉ học tập xa"), 201).path("leaveRequest");
        var manager = roles.create(f.club(), f.board().id(), new CreateRoleRequest("Quản lý thành viên", "blue", 3, "CLUB", List.of("MEM-05", "MEM-07")));
        var today = LocalDate.now(clock);
        positions.assign(f.club(), f.board().id(), new CreatePositionRequest(f.person().id(), "CUSTOM", manager.id(), f.club(), today, today.plusDays(30)));
        member.error("POST", f.base() + "/leave-requests/" + pending.path("id").asString() + "/decision",
            Map.of("action", "APPROVE", "version", pending.path("version").asLong()), 422, "SELF_TRANSITION");
        member.error("POST", f.base() + "/members/" + f.board().membership() + "/transitions",
            Map.of("action", "PUT_ON_LEAVE", "version", 0, "reason", "Không đủ thẩm quyền"), 403, "LEVEL_TOO_HIGH");
        var probation = fixture();
        jdbc.update("update membership set status = 'PROBATION' where id = ?", probation.person().membership());
        var probationary = signedIn(probation.person());
        probationary.error("POST", probation.base() + "/my-membership/leave-requests", Map.of("reason", "Xin tạm nghỉ thử việc"), 422, "INVALID_TRANSITION");
        assertThat(member.call("GET", f.base() + "/leave-requests?size=201", null, 200).path("size").asInt()).isEqualTo(200);
    }

    @Test
    void readsActualTaskAdvanceAndLoanBlockersBeforeResignation() throws Exception {
        var f = fixture();
        var now = Instant.now(clock);
        var today = LocalDate.now(clock);
        var task = tasks.save(com.clubee.server.modules.task.entity.Task.create(f.club(), "CLB kiểm thử",
            com.clubee.server.modules.task.entity.TaskScopeType.CLUB, null, "Công việc đang thực hiện", "",
            f.board().id(), f.person().id(), now, now.plusSeconds(3600), com.clubee.server.modules.task.entity.TaskPriority.MEDIUM));
        var fund = funds.saveAndFlush(com.clubee.server.modules.finance.entity.Fund.general(f.club()));
        var advance = advances.saveAndFlush(com.clubee.server.modules.finance.entity.Advance.propose(fund, f.person().id(), 100000,
            "Tạm ứng mua vật tư", com.clubee.server.modules.finance.entity.FinanceCategory.EQUIPMENT, today.plusDays(10)));
        var asset = assets.save(com.clubee.server.modules.asset.entity.Asset.create(f.club(), "Thiết bị kiểm thử",
            com.clubee.server.modules.asset.entity.AssetCategory.OTHER, 100000L, "Kho", f.board().id(), "", 2, 0, 0, 0, f.board().id()));
        var loan = com.clubee.server.modules.asset.entity.AssetLoan.request(f.club(), asset.getId(), asset.getName(), f.person().id(),
            "Thành viên kiểm thử", 1, "Phục vụ sinh hoạt", today, today.plusDays(5), now);
        loan.approve(f.board().id(), now);
        loan = loans.saveAndFlush(loan);
        var mine = signedIn(f.person()).call("GET", f.base() + "/my-membership", null, 200);
        var refs = new ArrayList<String>();
        mine.path("resignBlockers").forEach(blocker -> refs.add(blocker.path("refId").asString()));
        assertThat(refs).contains(task.getId().toString(), advance.getId().toString(), loan.getId().toString());
        assertThat(mine.path("allowedActions")).anySatisfy(action -> assertThat(action.asString()).isEqualTo("RESIGN"));
    }

    private Fixture fixture() {
        return fixtureFor(account(), account());
    }

    private Fixture fixtureFor(Actor board, Actor person) {
        UUID club = UUID.randomUUID();
        var today = LocalDate.now(clock);
        jdbc.update("""
            insert into club (id, name, short_name, field, description, founded_on, rules, collects_student_id, status,
                search_name, search_directory, created_at, updated_at, version)
            values (?, ?, 'KT', 'Học thuật', 'Dữ liệu kiểm thử', ?, '', false, 'ACTIVE', ?, ?, now(), now(), 0)
            """, club, "CLB kiểm thử " + club, today, "clb kiem thu " + club, "clb kiem thu " + club);
        var boardMembership = memberships.saveAndFlush(Membership.of(club, board.id(), MemberStatus.ACTIVE, today, null, null));
        var personMembership = memberships.saveAndFlush(Membership.of(club, person.id(), MemberStatus.ACTIVE, today, null, null));
        board = new Actor(board.id(), board.email(), board.password(), boardMembership.getId());
        person = new Actor(person.id(), person.email(), person.password(), personMembership.getId());
        var term = terms.startFirstTerm(club, today, board.id());
        access.initializeRoles(club);
        access.assignFounder(club, board.id(), today, term.endOn());
        var now = Instant.now(clock);
        var event = events.saveAndFlush(Event.create(club, "CLB", "Sự kiện kiểm thử", "", now.plusSeconds(3600), now.plusSeconds(7200),
            EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, board.id(), board.id(), board.id()));
        var sub = subs.save(EventSubcommittee.create(event.getId(), club, "Nội dung", "", null));
        staff.save(EventStaff.join(event.getId(), sub.getId(), person.id(), EventStaffKind.MEMBER, false, now));
        recorder.grant(club, board.id(), board.id(), PositionRole.EVENT_LEAD, event.getId(), event.getId(), club, "Phân công Trưởng BTC");
        return new Fixture(club, board, person, term.id(), event.getId(), sub.getId());
    }

    private UUID role(Fixture f, String scope) {
        return roles.create(f.club(), f.board().id(), new CreateRoleRequest("Điều phối " + scope, "blue", 5, scope, List.of("TASK-01"))).id();
    }

    private PositionResponse assign(Fixture f, UUID role, UUID scope, LocalDate from, LocalDate to) {
        return positions.assign(f.club(), f.board().id(), new CreatePositionRequest(f.person().id(), "EVENT_CUSTOM", role, scope, from, to));
    }

    private Actor account() {
        var password = UUID.randomUUID().toString();
        var email = "membership" + UUID.randomUUID() + "@example.test";
        var account = Account.register(email, "Thành viên kiểm thử", encoder.encode(password));
        account.activate();
        return new Actor(accounts.saveAndFlush(account).getId(), email, password, null);
    }

    private Browser signedIn(Actor actor) throws Exception {
        var browser = new Browser();
        browser.send("GET", "/me", null, true);
        browser.call("POST", "/auth/login", Map.of("email", actor.email(), "password", actor.password()), 200);
        browser.call("GET", "/me", null, 200);
        return browser;
    }

    private class Browser {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
        HttpResponse<String> send(String method, String path, Object body, boolean csrf) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json").method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            if (csrf && !method.equals("GET")) cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN")).findFirst().ifPresent(cookie -> request.header("X-XSRF-TOKEN", cookie.getValue()));
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
        JsonNode call(String method, String path, Object body, int status) throws Exception {
            var response = send(method, path, body, true);
            assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(status);
            return json.readTree(response.body());
        }
        void error(String method, String path, Object body, int status, String code) throws Exception {
            assertThat(call(method, path, body, status).path("code").asString()).isEqualTo(code);
        }
    }

    private record Actor(UUID id, String email, String password, UUID membership) {}
    private record Fixture(UUID club, Actor board, Actor person, UUID term, UUID event, UUID sub) {
        String base() { return "/clubs/" + club; }
    }
}
