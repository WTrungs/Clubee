package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.org.api.EventPositionRecorder;
import com.clubee.server.modules.term.api.HandoverLeadTransfer;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverLeadTransferService implements HandoverLeadTransfer {
    private final EventRepository events;
    private final EventPositionRecorder positions;
    private final EventGuard guard;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void replace(UUID clubId, UUID eventId, UUID expectedLead, UUID newLead, UUID actorId) {
        var event = events.findByIdAndClubIdForUpdate(eventId, clubId)
            .orElseThrow(() -> new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT));
        var current = event.getLeadAccountId();
        if (!event.effectiveStatus(Instant.now(clock)).isStaffActive() || !guard.isActiveMember(clubId, newLead)
            || (expectedLead == null ? current != null && guard.isActiveMember(clubId, current) : !Objects.equals(expectedLead, current))) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        event.transferLead(newLead);
        events.saveAndFlush(event);
        positions.transferForHandover(clubId, actorId, newLead, eventId);
    }
}
