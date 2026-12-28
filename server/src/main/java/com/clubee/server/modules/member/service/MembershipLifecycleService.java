package com.clubee.server.modules.member.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.*;
import com.clubee.server.modules.member.dto.MembershipRequests;
import com.clubee.server.modules.member.dto.MembershipResponses.*;
import com.clubee.server.modules.member.entity.LeaveRequest;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.entity.MembershipStatusChange;
import com.clubee.server.modules.member.repository.*;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MembershipLifecycleService {
    private final MembershipRepository memberships;
    private final LeaveRequestRepository requests;
    private final MembershipStatusChangeRepository history;
    private final MembershipOrgContext org;
    private final List<MembershipBlockerSource> sources;
    private final AccountDirectory accounts;
    private final ClubMutationLock locks;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Mine mine(UUID clubId, UUID actorId) {
        return mine(own(clubId, actorId), actorId);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail detail(UUID clubId, UUID membershipId, UUID viewerId) {
        own(clubId, viewerId);
        var membership = member(clubId, membershipId);
        if (membership.getJoinedOn() == null) throw error(ErrorCode.MEMBER_NOT_FOUND);
        return detail(membership, viewerId);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Leave> list(UUID clubId, UUID actorId, String status, int page, int size) {
        requireDecider(clubId, actorId);
        if (!Set.of("PENDING", "DECIDED").contains(status) || page < 0 || size < 1 || size > 200) throw error(ErrorCode.VALIDATION);
        Comparator<LeaveRequest> order = "PENDING".equals(status)
            ? Comparator.comparing(LeaveRequest::getCreatedAt).thenComparing(LeaveRequest::getId)
            : Comparator.comparing(LeaveRequest::getDecidedAt, Comparator.reverseOrder()).thenComparing(LeaveRequest::getId);
        var rows = requests.findByClubId(clubId).stream()
            .filter(request -> "PENDING".equals(status) == "PENDING".equals(request.getStatus())).sorted(order).toList();
        long from = Math.min((long) page * size, rows.size());
        var content = rows.subList((int) from, (int) Math.min(from + size, rows.size())).stream().map(request -> leave(request, actorId)).toList();
        return new PageResponse<>(content, page, size, rows.size(), (int) ((rows.size() + (long) size - 1) / size));
    }

    @Transactional
    public Mine request(UUID clubId, UUID actorId, String reason) {
        locks.acquire(clubId);
        var membership = own(clubId, actorId);
        if (requests.findByMembershipIdAndStatus(membership.getId(), "PENDING").isPresent()) throw error(ErrorCode.LEAVE_REQUEST_EXISTS);
        if (membership.getStatus() != MemberStatus.ACTIVE) throw error(ErrorCode.INVALID_TRANSITION);
        requireLeaveEligible(membership, true);
        validReason(reason, "reason");
        var request = requests.saveAndFlush(LeaveRequest.pending(clubId, membership.getId(), actorId, reason));
        recordRequest(request, actorId, "REQUEST_LEAVE", null, reason);
        notice(clubId, actorId, org.leaveManagers(clubId), name(actorId).fullName() + " xin tạm nghỉ", reason);
        return mine(membership, actorId);
    }

    @Transactional
    public Mine withdraw(UUID clubId, UUID actorId, UUID requestId, Long version) {
        locks.acquire(clubId);
        var membership = own(clubId, actorId);
        var request = requests.findByIdAndClubId(requestId, clubId).filter(item -> item.getMembershipId().equals(membership.getId()))
            .orElseThrow(() -> error(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        version(version, request.getVersion());
        pending(request);
        request.decide("WITHDRAWN", actorId, null, Instant.now(clock));
        requests.saveAndFlush(request);
        recordRequest(request, actorId, "WITHDRAW_LEAVE_REQUEST", "PENDING", null);
        return mine(membership, actorId);
    }

    @Transactional
    public Leave decide(UUID clubId, UUID actorId, UUID requestId, MembershipRequests.Decision body) {
        locks.acquire(clubId);
        requireDecider(clubId, actorId);
        var request = requests.findByIdAndClubId(requestId, clubId).orElseThrow(() -> error(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        if (!Set.of("APPROVE", "REJECT").contains(body.action())) throw error(ErrorCode.VALIDATION);
        version(body.version(), request.getVersion());
        pending(request);
        if (request.getAccountId().equals(actorId)) throw error(ErrorCode.SELF_TRANSITION);
        var membership = member(clubId, request.getMembershipId());
        String note = null;
        if ("APPROVE".equals(body.action())) {
            if (membership.getStatus() != MemberStatus.ACTIVE) throw error(ErrorCode.INVALID_TRANSITION);
            requireLeaveEligible(membership, false);
            change(membership, actorId, true, request.getReason());
        } else {
            note = body.note();
            validReason(note, "note");
        }
        request.decide("APPROVE".equals(body.action()) ? "APPROVED" : "REJECTED", actorId, note, Instant.now(clock));
        requests.saveAndFlush(request);
        recordRequest(request, actorId, "DECIDE_LEAVE_REQUEST", "PENDING", note);
        notice(clubId, actorId, Set.of(request.getAccountId()), "APPROVED".equals(request.getStatus())
            ? "Yêu cầu tạm nghỉ đã được duyệt" : "Yêu cầu tạm nghỉ đã bị từ chối", note);
        return leave(request, actorId);
    }

    @Transactional
    public Detail transition(UUID clubId, UUID membershipId, UUID actorId, MembershipRequests.Transition body) {
        locks.acquire(clubId);
        own(clubId, actorId);
        if (!org.inspect(clubId, actorId, actorId, null).canManage()) throw error(ErrorCode.FORBIDDEN);
        var membership = member(clubId, membershipId);
        supported(body.action());
        version(body.version(), membership.getVersion());
        if (actorId.equals(membership.getAccountId())) throw error(ErrorCode.SELF_TRANSITION);
        if (!org.inspect(clubId, actorId, membership.getAccountId(), membership.getMainDepartmentId()).outranks()) throw error(ErrorCode.LEVEL_TOO_HIGH);
        validReason(body.reason(), "reason");
        boolean leave = "PUT_ON_LEAVE".equals(body.action());
        if (leave ? membership.getStatus() != MemberStatus.ACTIVE : membership.getStatus() != MemberStatus.ON_LEAVE) throw error(ErrorCode.INVALID_TRANSITION);
        if (leave) requireLeaveEligible(membership, false);
        change(membership, actorId, leave, body.reason());
        if (leave) {
            requests.findByMembershipIdAndStatus(membershipId, "PENDING").ifPresent(request -> {
                request.decide("APPROVED", actorId, body.reason(), Instant.now(clock));
                requests.saveAndFlush(request);
                recordRequest(request, actorId, "DECIDE_LEAVE_REQUEST", "PENDING", body.reason());
            });
        }
        notice(clubId, actorId, Set.of(membership.getAccountId()), leave ? "Bạn đã chuyển sang Tạm nghỉ" : "Bạn đã trở lại Chính thức", body.reason());
        return detail(membership, actorId);
    }

    @Transactional
    public Mine returnMine(UUID clubId, UUID actorId, MembershipRequests.Transition body) {
        locks.acquire(clubId);
        var membership = own(clubId, actorId);
        if (!"RETURN".equals(body.action())) throw unsupported();
        version(body.version(), membership.getVersion());
        if (membership.getStatus() != MemberStatus.ON_LEAVE) throw error(ErrorCode.INVALID_TRANSITION);
        change(membership, actorId, false, null);
        notice(clubId, actorId, org.leaveManagers(clubId), name(actorId).fullName() + " đã quay lại sinh hoạt", null);
        return mine(membership, actorId);
    }

    private void change(Membership membership, UUID actorId, boolean leave, String reason) {
        var from = membership.getStatus();
        if (leave) membership.putOnLeave(); else membership.returnToActive();
        memberships.saveAndFlush(membership);
        Instant at = Instant.now(clock);
        history.saveAndFlush(MembershipStatusChange.of(membership.getClubId(), membership.getId(), actorId,
            name(actorId).fullName(), from, membership.getStatus(), reason, at));
        events.publishEvent(new MembershipStatusChanged(membership.getClubId(), membership.getId(), membership.getAccountId(),
            actorId, from, membership.getStatus(), reason, at));
    }

    private Mine mine(Membership membership, UUID viewerId) {
        var pending = requests.findByMembershipIdAndStatus(membership.getId(), "PENDING");
        var actions = new ArrayList<String>();
        if (membership.getStatus() == MemberStatus.ACTIVE && pending.isEmpty()) actions.add("REQUEST_LEAVE");
        if (pending.isPresent()) actions.add("WITHDRAW_LEAVE_REQUEST");
        if (membership.getStatus() == MemberStatus.ON_LEAVE) actions.add("RETURN");
        return new Mine(membership.getId(), membership.getStatus(), org.inspect(membership.getClubId(), viewerId,
            membership.getAccountId(), membership.getMainDepartmentId()).department(), membership.getJoinedOn(),
            requests.findFirstByMembershipIdOrderByCreatedAtDescIdDesc(membership.getId()).map(request -> leave(request, viewerId)).orElse(null),
            blockers(membership), sources.stream().flatMap(source -> source.resignBlockers(membership.getClubId(), membership.getAccountId()).stream()).distinct().toList(),
            List.copyOf(actions), membership.getVersion());
    }

    private Detail detail(Membership membership, UUID viewerId) {
        var context = org.inspect(membership.getClubId(), viewerId, membership.getAccountId(), membership.getMainDepartmentId());
        var actions = new ArrayList<String>();
        if (context.canManage() && context.outranks() && !viewerId.equals(membership.getAccountId())) {
            if (membership.getStatus() == MemberStatus.ACTIVE && blockers(membership).isEmpty()) actions.add("PUT_ON_LEAVE");
            if (membership.getStatus() == MemberStatus.ON_LEAVE) actions.add("RETURN");
        }
        Contact contact = context.seesContact() ? accounts.profileOf(membership.getAccountId()).map(profile -> new Contact(profile.email(), profile.phone())).orElse(null) : null;
        var changes = context.seesPrivate() ? history.findByMembershipIdOrderByChangedAtDescIdDesc(membership.getId()).stream()
            .map(change -> new StatusChange(change.getChangedAt(), new PersonName(change.getActorId(), change.getActorName()),
                change.getFromStatus(), change.getToStatus(), change.getReason())).toList() : null;
        var past = context.seesPrivate() ? memberships.findByAccountId(membership.getAccountId()).stream()
            .filter(item -> item.getClubId().equals(membership.getClubId()) && item.getStatus() == MemberStatus.LEFT && !item.getId().equals(membership.getId()))
            .map(item -> new Past(item.getId(), item.getJoinedOn(), item.getLeftOn(), null, null,
                departmentName(item, viewerId))).toList() : null;
        return new Detail(membership.getId(), name(membership.getAccountId()), membership.getStatus(), context.department(),
            context.positionTitles(), null, membership.getJoinedOn(), contact, null, null, null, context.seesPrivate() ? membership.getLeftOn() : null,
            null, null, null, context.seesPrivate() ? List.of() : null, changes, past, context.seesPrivate() ? List.of() : null,
            context.seesPrivate() ? 0 : null, List.copyOf(actions), membership.getVersion());
    }

    private Leave leave(LeaveRequest request, UUID viewerId) {
        var membership = member(request.getClubId(), request.getMembershipId());
        boolean decides = "PENDING".equals(request.getStatus()) && !viewerId.equals(request.getAccountId())
            && org.inspect(request.getClubId(), viewerId, request.getAccountId(), membership.getMainDepartmentId()).canDecide();
        return new Leave(request.getId(), request.getMembershipId(), name(request.getAccountId()),
            org.inspect(request.getClubId(), viewerId, request.getAccountId(), membership.getMainDepartmentId()).department(),
            request.getReason(), request.getStatus(), request.getCreatedAt(), request.getDecidedBy() == null ? null : name(request.getDecidedBy()),
            request.getDecidedAt(), request.getDecisionNote(), "PENDING".equals(request.getStatus()) ? blockers(membership) : List.of(),
            decides ? List.of("APPROVE", "REJECT") : List.of(), request.getVersion(), decides);
    }

    private List<String> blockers(Membership membership) {
        return leaveBlockers(membership).stream().map(MembershipBlockerSource.LeaveBlocker::message).distinct().toList();
    }

    private String departmentName(Membership membership, UUID viewerId) {
        var department = org.inspect(membership.getClubId(), viewerId, membership.getAccountId(), membership.getMainDepartmentId()).department();
        return department == null ? null : department.name();
    }

    private List<MembershipBlockerSource.LeaveBlocker> leaveBlockers(Membership membership) {
        return sources.stream().flatMap(source -> source.leaveBlockers(membership.getClubId(), membership.getAccountId()).stream()).toList();
    }

    private void requireLeaveEligible(Membership membership, boolean requesting) {
        var blockers = leaveBlockers(membership);
        if (!blockers.isEmpty()) {
            boolean standing = blockers.stream().anyMatch(item -> item.code().equals("HOLDS_STANDING_POSITION"));
            throw error(requesting || standing ? ErrorCode.HOLDS_STANDING_POSITION : ErrorCode.HANDOVER_APPOINTEE);
        }
    }

    private Membership own(UUID clubId, UUID actorId) {
        return memberships.findByClubIdAndAccountIdAndStatusNot(clubId, actorId, MemberStatus.LEFT)
            .filter(item -> item.getStatus().onRoster()).orElseThrow(() -> error(ErrorCode.NOT_A_MEMBER));
    }

    private Membership member(UUID clubId, UUID membershipId) {
        return memberships.findByIdAndClubId(membershipId, clubId).orElseThrow(() -> error(ErrorCode.MEMBER_NOT_FOUND));
    }

    private void requireDecider(UUID clubId, UUID actorId) {
        own(clubId, actorId);
        if (!org.inspect(clubId, actorId, actorId, null).canDecide()) throw error(ErrorCode.FORBIDDEN);
    }

    private PersonName name(UUID accountId) {
        return accounts.namesOf(List.of(accountId)).getOrDefault(accountId, new PersonName(accountId, "Không xác định tên"));
    }

    private void notice(UUID clubId, UUID actorId, Set<UUID> recipients, String title, String body) {
        events.publishEvent(new MembershipNotice(clubId, actorId, recipients.stream().filter(id -> !id.equals(actorId)).collect(java.util.stream.Collectors.toSet()), title, body));
    }

    private void recordRequest(LeaveRequest request, UUID actorId, String action, String before, String reason) {
        events.publishEvent(new MembershipActionRecorded(request.getClubId(), actorId, request.getId(), action, before, request.getStatus(), reason));
    }

    private static void pending(LeaveRequest request) {
        if (!"PENDING".equals(request.getStatus())) throw error(ErrorCode.REQUEST_CLOSED);
    }

    private static void supported(String action) {
        if (!Set.of("PUT_ON_LEAVE", "RETURN").contains(action)) throw unsupported();
    }

    private static BusinessException unsupported() {
        return error(ErrorCode.VALIDATION).withDetail("error.member.actionUnsupported");
    }

    private static void validReason(String reason, String field) {
        if (reason == null || reason.strip().length() < 5 || reason.strip().length() > 500) throw error(ErrorCode.VALIDATION).withFieldError(field, "validation.member.reason");
    }

    private static void version(Long expected, long actual) {
        if (expected == null || expected != actual) throw error(ErrorCode.VERSION_CONFLICT);
    }

    private static BusinessException error(ErrorCode code) { return new BusinessException(code); }
}
