package com.clubee.server.modules.term.service;

import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.TermDetailResponse;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.repository.HandoverRepository;
import com.clubee.server.modules.term.repository.TermRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TermHandoverMetadata {
    private final HandoverRepository handovers;
    private final TermRepository terms;
    private final HandoverService service;
    private final HandoverCatalogue catalogue;
    private final com.clubee.server.common.security.ClubMutationLock locks;

    @Transactional(readOnly = true)
    public List<TermListItemResponse> list(UUID clubId, UUID viewerId, List<TermListItemResponse> rows) {
        return rows.stream().map(row -> new TermListItemResponse(row.id(), row.name(), row.startOn(), row.endOn(),
            row.status(), row.version(), actions(clubId, row.id(), row.status(), viewerId, row.allowedActions()))).toList();
    }

    @Transactional
    public TermDetailResponse detail(UUID clubId, UUID viewerId, TermDetailResponse row) {
        locks.acquire(clubId);
        var handover = handovers.findByClubIdOrderByCreatedAtDesc(clubId).stream()
            .filter(item -> item.getFromTermId().equals(row.id()) || item.getToTermId().equals(row.id())).findFirst();
        Object progress = null;
        if (handover.filter(item -> "OPEN".equals(item.getStatus())).isPresent()) {
            var active = handover.get();
            var counts = HandoverCatalogue.counts(catalogue.sync(active, HandoverService.view(service.term(clubId, active.getFromTermId()))));
            progress = java.util.Map.of("pending", counts.get("pending"), "confirmed", counts.get("confirmed"));
        }
        return new TermDetailResponse(row.id(), row.name(), row.startOn(), row.endOn(), row.status(), row.createdAt(),
            row.createdBy(), row.closedAt(), row.departmentPlan(), handover.map(item -> item.getId()).orElse(null),
            progress, row.extensions(), row.positionsEndingWithTerm(),
            actions(clubId, row.id(), row.status(), viewerId, row.allowedActions()).stream()
                .filter(action -> !action.equals("VIEW_DETAILS") && !action.equals("VIEW_OVERVIEW")).toList(), row.version());
    }

    private List<String> actions(UUID clubId, UUID termId, TermStatus status, UUID viewerId, List<String> initial) {
        var actions = new ArrayList<>(initial);
        if (status != TermStatus.PREPARING) actions.add("VIEW_OVERVIEW");
        if (status == TermStatus.HANDING_OVER && !actions.contains("VIEW_DETAILS")) actions.add("VIEW_DETAILS");
        var open = handovers.findByClubIdAndStatus(clubId, "OPEN");
        if (status == TermStatus.PREPARING && open.isEmpty() && service.permitted(clubId, viewerId, "TERM-03")
            && terms.findByClubIdAndStatusIn(clubId, List.of(TermStatus.RUNNING)).isPresent()) actions.add("START_HANDOVER");
        open.filter(item -> item.getFromTermId().equals(termId) || item.getToTermId().equals(termId)).ifPresent(item -> {
            if (service.canView(item, viewerId)) actions.add("VIEW_HANDOVER");
            if (service.permitted(clubId, viewerId, "TERM-03")) actions.add("EDIT_APPOINTMENTS");
        });
        return actions.stream().distinct().toList();
    }
}
