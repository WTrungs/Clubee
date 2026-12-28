package com.clubee.server.modules.event.service;

import com.clubee.server.modules.member.api.MembershipEventParticipation;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipEventParticipationService implements MembershipEventParticipation {
    private final EventStaffRepository staff;
    private final EventRepository events;
    private final Clock clock;

    @Override
    public List<Participation> coHostedEvents(UUID sourceClubId, UUID accountId) {
        var rows = staff.findByAccountIdAndLeftAtIsNull(accountId).stream()
            .filter(row -> row.getKind() == EventStaffKind.CO_HOST && sourceClubId.equals(row.getSourceClubId())).toList();
        return events.findByIdIn(rows.stream().map(row -> row.getEventId()).distinct().toList()).stream()
            .filter(event -> event.effectiveStatus(Instant.now(clock)).isStaffActive())
            .map(event -> new Participation(event.getClubId(), event.getId(), rows.stream()
                .filter(row -> row.getEventId().equals(event.getId())).map(row -> row.getSubcommitteeId()).collect(Collectors.toSet()))).toList();
    }
}
