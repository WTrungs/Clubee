package com.clubee.server.modules.task.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import com.clubee.server.modules.term.api.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverTaskSource implements HandoverSourceProvider, HandoverTaskContext {
    private final TaskRepository tasks;
    private final AccountDirectory accounts;

    @Override
    public Set<HandoverItemKind> kinds() { return Set.of(HandoverItemKind.TASK); }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverSource> load(TermView from, LocalDate today, Instant now) {
        var open = tasks.findByClubId(from.clubId()).stream()
            .filter(task -> task.getScopeType() == TaskScopeType.CLUB && task.getStatus().isOpen()).toList();
        var names = open.isEmpty() ? Map.<UUID, PersonName>of()
            : accounts.namesOf(open.stream().flatMap(task -> Stream.of(task.getOwnerId(), task.getAssignerId())).distinct().toList());
        return open.stream().map(task -> {
            var info = new HandoverPayload.TaskInfo("CLUB", task.getClubName(), person(names, task.getOwnerId()), person(names, task.getAssignerId()),
                task.getStatus().name(), task.getDueAt(), task.getDueAt().isBefore(now));
            return new HandoverSource(HandoverItemKind.TASK, task.getId(), task.getTitle(),
                new HandoverPayload(null, null, null, info, null, null), List.of(revision(task)), task.getDueAt().toString());
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverSource.Revision> openEventTasks(UUID clubId, UUID eventId, List<UUID> subcommitteeIds) {
        return tasks.findByClubId(clubId).stream().filter(task -> task.getStatus().isOpen()
            && (task.getScopeType() == TaskScopeType.EVENT && eventId.equals(task.getScopeId())
                || task.getScopeType() == TaskScopeType.SUBCOMMITTEE && subcommitteeIds.contains(task.getScopeId())))
            .map(HandoverTaskSource::revision).sorted(Comparator.comparing(HandoverSource.Revision::id)).toList();
    }

    private static HandoverSource.Revision revision(Task task) {
        return new HandoverSource.Revision(task.getId().toString(), task.getVersion(), task.getStatus().name());
    }

    private static PersonName person(Map<UUID, PersonName> names, UUID id) {
        return names.getOrDefault(id, new PersonName(id, "Người dùng không còn tồn tại"));
    }
}
