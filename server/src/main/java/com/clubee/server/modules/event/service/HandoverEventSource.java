package com.clubee.server.modules.event.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.term.api.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverEventSource implements HandoverSourceProvider, HandoverEventContext {
    private final EventRepository events;
    private final EventSubcommitteeRepository subcommittees;
    private final ObjectProvider<HandoverTaskContext> tasks;
    private final AccountDirectory accounts;
    private final EventGuard guard;

    @Override
    public Set<HandoverItemKind> kinds() { return Set.of(HandoverItemKind.EVENT); }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, FundEventRef> fundEvents(UUID clubId, Set<UUID> eventIds) {
        var result = new LinkedHashMap<UUID, FundEventRef>();
        events.findByClubIdOrderByStartAtDescIdDesc(clubId).stream().filter(event -> eventIds.contains(event.getId()))
            .forEach(event -> result.put(event.getId(), new FundEventRef(event.getName(), event.getStartAt())));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverSource> load(TermView from, LocalDate today, Instant now) {
        return events.findByClubIdOrderByStartAtDescIdDesc(from.clubId()).stream().filter(event -> {
            var status = event.effectiveStatus(now);
            return status != EventStatus.DRAFT && status != EventStatus.CLOSED && status != EventStatus.CANCELLED;
        }).map(event -> {
            var status = event.effectiveStatus(now);
            var subIds = subcommittees.findByEventIdOrderByCreatedAtAscIdAsc(event.getId()).stream().map(sub -> sub.getId()).toList();
            var related = tasks.getObject().openEventTasks(from.clubId(), event.getId(), subIds);
            var leadId = event.getLeadAccountId();
            PersonName lead = status.isStaffActive() && leadId != null && guard.isActiveMember(from.clubId(), leadId)
                ? accounts.namesOf(List.of(leadId)).getOrDefault(leadId, new PersonName(leadId, "Người dùng không còn tồn tại")) : null;
            var payload = new HandoverPayload(null, null, new HandoverPayload.EventInfo(status.name(), event.getStartAt(), event.getEndAt(),
                lead, related.size(), status.isStaffActive()), null, null, null);
            var revisions = new ArrayList<>(related);
            revisions.add(new HandoverSource.Revision(event.getId().toString(), event.getVersion(), status.name()));
            return new HandoverSource(HandoverItemKind.EVENT, event.getId(), event.getName(), payload, revisions, event.getStartAt().toString());
        }).toList();
    }
}
