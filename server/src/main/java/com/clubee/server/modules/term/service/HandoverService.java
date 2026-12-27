package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.HandoverChanged;
import com.clubee.server.modules.term.api.TermHandoverContext;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.HandoverManagementResponse;
import com.clubee.server.modules.term.dto.HandoverManagementResponse.*;
import com.clubee.server.modules.term.dto.SaveAppointmentsRequest;
import com.clubee.server.modules.term.dto.StartHandoverRequest;
import com.clubee.server.modules.term.entity.ElectedAppointment;
import com.clubee.server.modules.term.entity.Handover;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.HandoverRepository;
import com.clubee.server.modules.term.repository.TermRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HandoverService {
    private static final Set<String> BOARD = Set.of("PRESIDENT", "VICE_PRESIDENT", "TREASURER");
    private static final Set<String> ROLES = Set.of("PRESIDENT", "VICE_PRESIDENT", "TREASURER", "DEPARTMENT_HEAD", "DEPARTMENT_VICE_HEAD");
    private final HandoverRepository handovers;
    private final TermRepository terms;
    private final MembershipQuery memberships;
    private final AccountDirectory accounts;
    private final ObjectProvider<TermHandoverContext> access;
    private final TermPreparationService preparation;
    private final ClubMutationLock locks;
    private final ApplicationEventPublisher events;
    private final ObjectProvider<HandoverCatalogue> catalogue;

    @Transactional
    public HandoverManagementResponse start(UUID clubId, UUID actorId, StartHandoverRequest request) {
        locks.acquire(clubId);
        requirePermission(clubId, actorId, "TERM-03");
        if (handovers.findByClubIdAndStatus(clubId, "OPEN").isPresent()) throw new BusinessException(ErrorCode.HANDOVER_EXISTS);
        var from = terms.findByClubIdAndStatusIn(clubId, TermStatus.CURRENT)
            .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TRANSITION));
        var to = terms.findByClubIdAndStatusIn(clubId, List.of(TermStatus.PREPARING))
            .orElseThrow(() -> new BusinessException(ErrorCode.NO_PREPARING_TERM));
        if (from.getStatus() != TermStatus.RUNNING || !from.getId().equals(request.fromTermId())
            || !to.getId().equals(request.toTermId())) throw new BusinessException(ErrorCode.INVALID_TRANSITION);
        from.startHandover();
        terms.saveAndFlush(from);
        var handover = handovers.saveAndFlush(Handover.start(clubId, from.getId(), to.getId(), person(actorId)));
        catalogue.getObject().sync(handover, view(from));
        publish(handover, actorId, "HANDOVER_START", null, Map.of("fromTermId", from.getId(), "toTermId", to.getId()), List.of());
        terms.flush();
        return response(handover, actorId);
    }

    @Transactional(readOnly = true)
    public HandoverManagementResponse appointments(UUID clubId, UUID id, UUID viewerId) {
        requirePermission(clubId, viewerId, "TERM-03");
        return response(find(clubId, id), viewerId);
    }

    @Transactional
    public HandoverManagementResponse save(UUID clubId, UUID id, UUID actorId, SaveAppointmentsRequest request) {
        locks.acquire(clubId);
        requirePermission(clubId, actorId, "TERM-03");
        var handover = find(clubId, id);
        if (request.version() == null || request.version() < 0) throw new BusinessException(ErrorCode.VALIDATION)
            .withFieldError("version", "validation.version.required");
        if (request.version() != handover.getVersion()) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        if (!"OPEN".equals(handover.getStatus())) throw new BusinessException(ErrorCode.HANDOVER_CLOSED);
        var options = options(handover);
        var error = new BusinessException(ErrorCode.VALIDATION);
        if (request.appointments() == null || request.appointments().size() > 60) throw error
            .withFieldError("appointments", "validation.handover.appointments");
        var keys = new HashSet<String>();
        var selected = new ArrayList<ElectedAppointment>();
        for (int i = 0; i < request.appointments().size(); i++) {
            var row = request.appointments().get(i);
            String field = "appointments[" + i + "]";
            if (row == null || row.role() == null || !ROLES.contains(row.role())) {
                error.withFieldError(field + ".role", "validation.handover.role");
                continue;
            }
            if (BOARD.contains(row.role()) ? row.departmentId() != null
                : options.stream().noneMatch(option -> option.id().equals(row.departmentId()))) {
                error.withFieldError(field + ".departmentId", "validation.handover.department");
            }
            if (eligibility(clubId, row.role(), row.departmentId(), row.userId(), options) != null) {
                error.withFieldError(field + ".userId", "validation.handover.candidate");
            }
            String key = key(row.role(), row.departmentId(), row.userId());
            if (!keys.add(key)) error.withFieldError(field + ".userId", "validation.handover.duplicate");
            var previous = handover.getAppointments().stream()
                .filter(item -> key(item.role(), item.departmentId(), item.userId()).equals(key)).findFirst();
            selected.add(new ElectedAppointment(previous.map(ElectedAppointment::id).orElseGet(UUID::randomUUID),
                row.role(), row.departmentId(), row.userId()));
        }
        if (!error.getFieldErrorKeys().isEmpty()) throw error;
        var before = handover.getAppointments();
        var previousBoard = before.stream().filter(item -> BOARD.contains(item.role())).map(ElectedAppointment::userId).toList();
        var added = selected.stream().filter(item -> BOARD.contains(item.role()) && !previousBoard.contains(item.userId()))
            .map(ElectedAppointment::userId).distinct().toList();
        handover.replaceAppointments(selected);
        handovers.saveAndFlush(handover);
        publish(handover, actorId, "HANDOVER_APPOINTMENTS", Map.of("appointments", before), Map.of("appointments", selected), added);
        terms.flush();
        return response(handover, actorId);
    }

    @Transactional(readOnly = true)
    public PageResponse<Candidate> candidates(UUID clubId, UUID id, UUID viewerId, String q, UUID departmentId, int page, int size) {
        requirePermission(clubId, viewerId, "TERM-03");
        var handover = find(clubId, id);
        validatePage(page, size);
        var options = options(handover);
        if (departmentId != null && options.stream().noneMatch(option -> option.id().equals(departmentId))) {
            throw new BusinessException(ErrorCode.VALIDATION);
        }
        var rows = memberships.findActiveByClub(clubId).stream()
            .filter(member -> departmentId == null || departmentId.equals(member.mainDepartmentId()))
            .map(member -> new Candidate(person(member.accountId()), options.stream()
                .filter(option -> option.id().equals(member.mainDepartmentId())).findFirst().orElse(null)))
            .filter(row -> q == null || row.person().fullName().toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT)))
            .sorted(Comparator.comparing((Candidate row) -> row.person().fullName()).thenComparing(row -> row.person().id()))
            .toList();
        int start = (int) Math.min((long) page * size, rows.size());
        return new PageResponse<>(rows.subList(start, Math.min(start + size, rows.size())), page, size,
            rows.size(), (rows.size() + size - 1) / size);
    }

    public static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw new BusinessException(ErrorCode.VALIDATION);
    }

    public void requireMember(UUID clubId, UUID viewerId) {
        memberships.findCurrent(clubId, viewerId).filter(MembershipView::canAccessClub)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
    }

    public void requirePermission(UUID clubId, UUID viewerId, String permission) {
        requireMember(clubId, viewerId);
        if (!permitted(clubId, viewerId, permission)) throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    public boolean permitted(UUID clubId, UUID viewerId, String permission) {
        return access.getObject().hasPermission(clubId, viewerId, permission);
    }

    public Handover find(UUID clubId, UUID id) {
        return handovers.findByIdAndClubId(id, clubId).orElseThrow(() -> new BusinessException(ErrorCode.HANDOVER_NOT_FOUND));
    }

    public boolean canView(Handover handover, UUID viewerId) {
        var member = memberships.findCurrent(handover.getClubId(), viewerId);
        if (member.filter(MembershipView::canAccessClub).isEmpty()) return false;
        return permitted(handover.getClubId(), viewerId, "TERM-04") || permitted(handover.getClubId(), viewerId, "TERM-05") || member.get().status() == MemberStatus.ACTIVE
            && handover.getAppointments().stream().anyMatch(row -> row.userId().equals(viewerId) && BOARD.contains(row.role()));
    }

    public HandoverManagementResponse response(Handover handover, UUID viewerId) {
        var options = options(handover);
        var appointments = handover.getAppointments().stream().map(row -> {
            String problem = eligibility(handover.getClubId(), row.role(), row.departmentId(), row.userId(), options);
            return new Appointment(row.id(), row.role(), options.stream().filter(option -> option.id().equals(row.departmentId())).findFirst().orElse(null),
                person(row.userId()), problem == null, problem);
        }).toList();
        var actions = new ArrayList<String>();
        if ("OPEN".equals(handover.getStatus()) && permitted(handover.getClubId(), viewerId, "TERM-03")) actions.add("EDIT_APPOINTMENTS");
        if (canView(handover, viewerId)) actions.add("VIEW_HANDOVER");
        return new HandoverManagementResponse(handover.getId(), summary(term(handover.getClubId(), handover.getFromTermId())),
            summary(term(handover.getClubId(), handover.getToTermId())), handover.getStatus(), appointments, options, actions, handover.getVersion());
    }

    public List<DepartmentOption> options(Handover handover) {
        return preparation.plan(term(handover.getClubId(), handover.getToTermId())).stream()
            .filter(entry -> !entry.dropped() && entry.departmentId() != null)
            .map(entry -> new DepartmentOption(entry.departmentId(), entry.name())).toList();
    }

    public Term term(UUID clubId, UUID id) {
        return terms.findByIdAndClubId(id, clubId).orElseThrow(() -> new BusinessException(ErrorCode.TERM_NOT_FOUND));
    }

    public static Summary summary(Term term) {
        return new Summary(term.getId(), term.getName(), term.getStartOn(), term.getEndOn(), term.getStatus());
    }

    public static com.clubee.server.modules.term.api.TermView view(Term term) {
        return new com.clubee.server.modules.term.api.TermView(term.getId(), term.getClubId(), term.getName(),
            term.getStartOn(), term.getEndOn(), term.getStatus());
    }

    private String eligibility(UUID clubId, String role, UUID departmentId, UUID userId, List<DepartmentOption> options) {
        var member = userId == null ? java.util.Optional.<MembershipView>empty() : memberships.findCurrent(clubId, userId);
        if (member.isEmpty() || member.get().status() != MemberStatus.ACTIVE) return "Người được bầu không còn là thành viên Chính thức.";
        if (BOARD.contains(role)) return null;
        if (options.stream().noneMatch(option -> option.id().equals(departmentId))) return "Ban không được giữ trong kế hoạch nhiệm kỳ mới.";
        return Objects.equals(departmentId, member.get().mainDepartmentId()) ? null : "Người được bầu không có ban chính là ban này.";
    }

    private PersonName person(UUID id) {
        return accounts.namesOf(List.of(id)).getOrDefault(id, new PersonName(id, "Người dùng không còn tồn tại"));
    }

    private static String key(String role, UUID departmentId, UUID userId) {
        return role + "|" + departmentId + "|" + userId;
    }

    private void publish(Handover handover, UUID actorId, String action, Map<String, Object> before,
        Map<String, Object> after, List<UUID> added) {
        events.publishEvent(new HandoverChanged(handover.getClubId(), handover.getId(), actorId,
            term(handover.getClubId(), handover.getToTermId()).getName(), action, before, after, added));
    }
}
