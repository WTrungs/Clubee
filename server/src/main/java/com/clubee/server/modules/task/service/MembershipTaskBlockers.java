package com.clubee.server.modules.task.service;

import com.clubee.server.modules.member.api.MembershipBlockerSource;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipTaskBlockers implements MembershipBlockerSource {
    private final TaskRepository tasks;
    private final EventTaskScopeProvider events;
    private final com.clubee.server.modules.member.api.MembershipEventParticipation participation;

    @Override
    public List<Blocker> resignBlockers(UUID clubId, UUID accountId) {
        var result = new ArrayList<Blocker>();
        var external = participation.coHostedEvents(clubId, accountId);
        var candidates = new ArrayList<>(tasks.findByClubId(clubId));
        external.stream().map(row -> row.hostClubId()).distinct().forEach(host -> candidates.addAll(tasks.findByClubId(host).stream()
            .filter(task -> external.stream().anyMatch(event -> event.hostClubId().equals(host)
                && (task.getScopeType() == TaskScopeType.EVENT && event.eventId().equals(task.getScopeId())
                    || task.getScopeType() == TaskScopeType.SUBCOMMITTEE && event.subcommitteeIds().contains(task.getScopeId())))).toList()));
        for (var task : candidates) {
            if (!task.getStatus().isOpen()) continue;
            if (task.getScopeType() != TaskScopeType.CLUB && events.findScope(task.getClubId(), task.getScopeType().name(), task.getScopeId())
                .map(scope -> scope.readOnly()).orElse(true)) continue;
            if (accountId.equals(task.getOwnerId())) result.add(new Blocker("TASK", task.getId(), task.getClubId(), task.getTitle()));
            if (accountId.equals(task.getAssignerId()) && !accountId.equals(task.getOwnerId())) result.add(new Blocker("TASK_REVIEW", task.getId(), task.getClubId(), task.getTitle()));
        }
        return List.copyOf(result);
    }
}
