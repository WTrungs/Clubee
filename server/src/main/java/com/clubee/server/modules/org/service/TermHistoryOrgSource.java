package com.clubee.server.modules.org.service;

import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.org.repository.*;
import com.clubee.server.modules.org.entity.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TermHistoryOrgSource implements TermHistorySource {
    private final tools.jackson.databind.json.JsonMapper json;
    private final PositionAssignmentRepository positions;
    private final ClubRoleRepository roles;
    private final DepartmentRepository departments;
    private final PositionSnapshots snapshots;

    @Override
    @Transactional(readOnly = true)
    public Contribution capture(TermView term) {
        var board = new ArrayList<Map<String, Object>>();
        var byDepartment = new LinkedHashMap<UUID, List<Map<String, Object>>>();
        for (var position : positions.findByClubId(term.clubId())) {
            if (!position.getRole().isStanding() || !term.id().equals(position.getTermId())) continue;
            var end = position.getRevokedOn() == null ? position.getEndOn() : position.getRevokedOn();
            if (position.getStartOn().isAfter(term.endOn()) || end != null && (end.isBefore(term.startOn()) || end.isBefore(position.getStartOn()))) continue;
            var role = roles.findByClubIdAndIdIn(term.clubId(), List.of(position.getClubRoleId())).stream().findFirst().orElseThrow(() -> new com.clubee.server.common.exception.BusinessException(com.clubee.server.common.exception.ErrorCode.ORG_DATA_INCONSISTENT));
            var snapshot = position.getRevokedAt() == null ? snapshots.current(position, role) : snapshots.historical(position);
            var row = new LinkedHashMap<String, Object>();
            row.put("id", position.getId()); row.put("role", position.getRole()); row.put("roleName", snapshot.role().name());
            row.put("person", snapshot.holder()); row.put("startOn", position.getStartOn()); row.put("endOn", end);
            row.put("revoked", position.getRevokedAt() != null);
            if (position.getScopeType() == ScopeType.CLUB) board.add(row);
            else byDepartment.computeIfAbsent(position.getScopeId(), ignored -> new ArrayList<>()).add(row);
        }
        var sections = departments.findByClubId(term.clubId()).stream()
            .filter(row -> (term.status() == TermStatus.CLOSED || row.getStatus() == DepartmentStatus.ACTIVE) && (term.id().equals(row.getTermId()) || byDepartment.containsKey(row.getId())))
            .sorted(Comparator.comparing(Department::getName).thenComparing(Department::getId))
            .map(row -> Map.of("id", row.getId(), "name", row.getName(), "holders", byDepartment.getOrDefault(row.getId(), List.of()))).toList();
        return json.convertValue(Map.of("board", board, "departments", sections), Contribution.class);
    }
}
