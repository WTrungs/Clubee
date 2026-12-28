package com.clubee.server.modules.term.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.TermHandoverContext;
import com.clubee.server.modules.term.entity.Handover;
import com.clubee.server.modules.term.entity.HandoverItem;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HandoverConfirmationPolicy {
    private static final Set<String> BOARD = Set.of("PRESIDENT", "VICE_PRESIDENT", "TREASURER");
    private final MembershipQuery memberships;
    private final ObjectProvider<TermHandoverContext> access;

    public boolean elected(Handover handover, UUID viewer) {
        return memberships.findCurrent(handover.getClubId(), viewer).filter(member -> member.status() == MemberStatus.ACTIVE).isPresent()
            && appointed(handover, viewer);
    }

    static boolean appointed(Handover handover, UUID viewer) {
        return handover.getAppointments().stream().anyMatch(row -> row.userId().equals(viewer) && BOARD.contains(row.role()));
    }

    public boolean substitute(Handover handover, UUID viewer) {
        return memberships.findCurrent(handover.getClubId(), viewer).filter(MembershipView::canAccessClub).isPresent()
            && access.getObject().hasPermission(handover.getClubId(), viewer, "TERM-04") && !elected(handover, viewer);
    }

    public boolean eligibleLead(UUID clubId, UUID person) {
        return person != null && memberships.findCurrent(clubId, person)
            .filter(member -> member.status() == MemberStatus.ACTIVE || member.status() == MemberStatus.PROBATION).isPresent();
    }

    public static boolean needsDecision(HandoverItem item) {
        return item.getPayload().event() != null && item.getPayload().event().needsLeadDecision();
    }

    public record Access(boolean confirm, boolean substitute) {
    }

    public Access access(Handover handover, UUID viewer) {
        if (!"OPEN".equals(handover.getStatus())) return new Access(false, false);
        boolean incoming = elected(handover, viewer);
        return new Access(incoming, !incoming && substitute(handover, viewer));
    }

    public List<String> actions(HandoverItem item, Access viewer) {
        if ("RESOLVED".equals(item.getStatus())) return List.of();
        if (viewer.confirm() && ("PENDING".equals(item.getStatus()) || needsDecision(item))) return List.of("CONFIRM");
        if (viewer.substitute() && "PENDING".equals(item.getStatus())
            && (!needsDecision(item) || item.getPayload().event().lead() != null)) return List.of("SUBSTITUTE_CONFIRM");
        return List.of();
    }
}
