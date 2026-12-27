package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.*;
import com.clubee.server.modules.org.repository.*;
import com.clubee.server.modules.term.api.HandoverCompletionContext;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverCompletionContextService implements HandoverCompletionContext {
    private final PositionAssignmentRepository positions;
    private final ClubRoleRepository roles;
    private final ClubRolePermissionRepository permissions;
    private final DepartmentRepository departments;
    private final PositionSnapshots snapshots;
    private final PositionQueryService queries;
    private final PositionJournal journal;
    private final GovernanceContinuity governance;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Inspection inspect(TermView from, List<Appointment> appointments, boolean replacingLead) {
        var blockers = new ArrayList<String>();
        var selected = selected(from);
        var kinds = new HashSet<PositionRole>();
        appointments.forEach(row -> kinds.add(PositionRole.valueOf(row.role())));
        if (replacingLead) kinds.add(PositionRole.EVENT_LEAD);
        var active = new HashMap<PositionRole, ClubRole>();
        for (var kind : kinds) {
            var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(from.clubId(), kind);
            if (role.isEmpty() || role.get().getScopeType() != expectedScope(kind)) {
                blockers.add("Role " + kind.title() + " không còn hoạt động hoặc sai phạm vi.");
            } else active.put(kind, role.get());
        }
        boolean administrator = appointments.stream().anyMatch(row -> {
            var role = active.get(PositionRole.valueOf(row.role()));
            if (role == null || role.getScopeType() != ScopeType.CLUB) return false;
            var codes = permissions.findByRoleIdIn(List.of(role.getId())).stream().map(ClubRolePermission::getPermissionCode).toList();
            return codes.containsAll(List.of("ORG-06", "ORG-11"));
        });
        if (!administrator) blockers.add("Nhiệm kỳ mới phải có người giữ cả quyền Sửa role và Gán chức vụ ở phạm vi CLB.");
        return new Inspection(selected.size(), List.copyOf(blockers));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void finishPositions(TermView from, UUID actorId, LocalDate today) {
        for (var position : selected(from)) {
            var role = roles.findByClubIdAndIdIn(from.clubId(), List.of(position.getClubRoleId())).stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
            if (position.getAssignmentSnapshot() == null) snapshots.capture(position, role);
            var before = queries.response(position, actorId, false);
            var lastDay = today.minusDays(1);
            if (position.getRevokedAt() == null && position.getEndOn().equals(from.endOn()) && position.getEndOn().isBefore(lastDay)) {
                position.adjustPeriod(position.getStartOn(), lastDay);
            }
            if (position.getStartOn().isAfter(today)) lastDay = position.getStartOn().minusDays(1);
            if (lastDay.isAfter(position.getEndOn())) lastDay = position.getEndOn();
            var reason = "Kết thúc " + from.name();
            position.forceRevoke(lastDay, Instant.now(clock), reason);
            positions.saveAndFlush(position);
            journal.record(position, actorId, "REVOKE_ROLE", today, before, queries.response(position, actorId, false), reason);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(TermView to, List<HandoverCompletionContext.Department> plan, List<Appointment> appointments, UUID actorId) {
        for (var entry : plan) {
            if (entry.id() == null) {
                departments.saveAndFlush(com.clubee.server.modules.org.entity.Department.create(to.clubId(), to.id(), entry.name(), entry.description()));
            } else {
                var department = departments.findByIdAndClubId(entry.id(), to.clubId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
                if (entry.dropped()) department.close(to.startOn(), "Bỏ khi chuyển sang " + to.name());
                else {
                    department.change(entry.name(), entry.description());
                    department.transferToTerm(to.id());
                }
                departments.saveAndFlush(department);
            }
        }
        for (var row : appointments) {
            var kind = PositionRole.valueOf(row.role());
            var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(to.clubId(), kind)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_MISSING));
            var scope = row.departmentId() == null ? to.clubId() : row.departmentId();
            var position = PositionAssignment.assigned(to.clubId(), row.userId(), role, scope, to.startOn(), to.endOn(), actorId, to.id(), null);
            snapshots.capture(position, role);
            positions.saveAndFlush(position);
            journal.record(position, actorId, "GRANT_ROLE", to.startOn(), null, queries.response(position, actorId, false), "Gán chức khi hoàn tất bàn giao");
        }
        governance.require(to.clubId());
    }

    private List<PositionAssignment> selected(TermView from) {
        var today = LocalDate.now(clock);
        var result = new ArrayList<PositionAssignment>();
        for (var position : positions.findByClubId(from.clubId())) {
            if (!position.getRole().isStanding()) continue;
            boolean open = position.getRevokedOn() == null ? position.getEndOn() == null
                || !position.getEndOn().isBefore(today) || position.getEndOn().equals(from.endOn())
                : !position.getRevokedOn().isBefore(today);
            if (!from.id().equals(position.getTermId())) {
                if (open) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
                continue;
            }
            if (!StandingPositionPeriod.consistent(position, from)) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
            var role = roles.findByClubIdAndIdIn(from.clubId(), List.of(position.getClubRoleId())).stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
            if (role.getScopeType() != position.getScopeType() || (role.getTemplateKey() == null
                ? position.getRole() != PositionRole.CUSTOM : role.getTemplateKey() != position.getRole())
                || position.getScopeType() == ScopeType.CLUB && !from.clubId().equals(position.getScopeId())) {
                throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
            }
            if (open) result.add(position);
        }
        return result.stream().sorted(Comparator.comparing(PositionAssignment::getId)).toList();
    }

    private static ScopeType expectedScope(PositionRole kind) {
        return kind == PositionRole.EVENT_LEAD ? ScopeType.EVENT
            : PositionRole.BOARD.contains(kind) ? ScopeType.CLUB : ScopeType.DEPARTMENT;
    }
}
