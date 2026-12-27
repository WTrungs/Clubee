package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.dto.HandoverDetailResponse;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.term.api.HandoverItemKind;
import com.clubee.server.modules.term.dto.HandoverItemResponse;
import com.clubee.server.modules.term.entity.Handover;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HandoverReadService {
    private final HandoverService service;
    private final HandoverCatalogue catalogue;
    private final ClubMutationLock locks;
    private final HandoverConfirmationPolicy confirmations;
    private final HandoverCompletionPolicy completion;

    @Transactional
    public HandoverDetailResponse detail(UUID clubId, UUID id, UUID viewerId) {
        var handover = accessible(clubId, id, viewerId);
        var stored = catalogue.sync(handover, HandoverService.view(service.term(clubId, handover.getFromTermId())));
        return response(handover, stored, viewerId);
    }

    public HandoverDetailResponse response(Handover handover, List<com.clubee.server.modules.term.entity.HandoverItem> stored, UUID viewerId) {
        var management = service.response(handover, viewerId);
        var counts = HandoverCatalogue.counts(stored);
        var permissions = confirmations.access(handover, viewerId);
        var actionKinds = new LinkedHashMap<String, Integer>();
        for (var kind : HandoverItemKind.values()) actionKinds.put(kind.name(), (int) stored.stream()
            .filter(item -> item.getKind() == kind && HandoverItemResponse.from(item, confirmations.actions(item, permissions)).actionRequired()).count());
        var evaluation = completion.evaluate(handover, stored, viewerId);
        var actions = new java.util.ArrayList<>(management.allowedActions().stream().filter(action -> !action.equals("VIEW_HANDOVER")).toList());
        if ("OPEN".equals(handover.getStatus())) {
            if (service.permitted(handover.getClubId(), viewerId, "TERM-05")) actions.add("COMPLETE");
            if (permissions.confirm()) actions.add("CONFIRM");
            if (permissions.substitute()) actions.add("SUBSTITUTE_CONFIRM");
        }
        return new HandoverDetailResponse(handover.getId(), management.fromTerm(), management.toTerm(), handover.getStatus(),
            handover.getCreatedAt(), new PersonName(handover.getStartedBy(), handover.getActorName()), handover.getCompletedAt(),
            handover.getCompletedBy() == null ? null : new PersonName(handover.getCompletedBy(), handover.getCompletedByName()),
            management.appointments(), management.departmentOptions(), counts,
            evaluation.blockers(), evaluation.preview(),
            actions, handover.getVersion(), Map.of("total", actionKinds.values().stream().mapToInt(Integer::intValue).sum(), "byKind", actionKinds));
    }

    @Transactional
    public PageResponse<HandoverItemResponse> items(UUID clubId, UUID id, UUID viewerId, String kind, String status, int page, int size) {
        var handover = accessible(clubId, id, viewerId);
        HandoverService.validatePage(page, size);
        HandoverItemKind selected = null;
        if (kind != null) {
            try { selected = HandoverItemKind.valueOf(kind); }
            catch (IllegalArgumentException error) { throw new BusinessException(ErrorCode.VALIDATION); }
        }
        if (status != null && !List.of("PENDING", "CONFIRMED", "RESOLVED").contains(status)) throw new BusinessException(ErrorCode.VALIDATION);
        var chosen = selected;
        var permissions = confirmations.access(handover, viewerId);
        var rows = catalogue.sync(handover, HandoverService.view(service.term(clubId, handover.getFromTermId()))).stream()
            .filter(item -> chosen == null || item.getKind() == chosen)
            .filter(item -> status == null || item.getStatus().equals(status))
            .map(item -> HandoverItemResponse.from(item, confirmations.actions(item, permissions))).toList();
        int start = (int) Math.min((long) page * size, rows.size());
        return new PageResponse<>(rows.subList(start, Math.min(start + size, rows.size())), page, size, rows.size(), (rows.size() + size - 1) / size);
    }

    private Handover accessible(UUID clubId, UUID id, UUID viewerId) {
        locks.acquire(clubId);
        service.requireMember(clubId, viewerId);
        var handover = service.find(clubId, id);
        if (!service.canView(handover, viewerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        return handover;
    }
}
