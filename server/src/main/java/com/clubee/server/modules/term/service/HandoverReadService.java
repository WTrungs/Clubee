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

    @Transactional
    public HandoverDetailResponse detail(UUID clubId, UUID id, UUID viewerId) {
        var handover = accessible(clubId, id, viewerId);
        var stored = catalogue.sync(handover, HandoverService.view(service.term(clubId, handover.getFromTermId())));
        var management = service.response(handover, viewerId);
        var counts = HandoverCatalogue.counts(stored);
        var actionKinds = new LinkedHashMap<String, Integer>();
        for (var kind : HandoverItemKind.values()) actionKinds.put(kind.name(), 0);
        var blockers = new java.util.ArrayList<String>();
        if (management.appointments().stream().noneMatch(row -> row.role().equals("PRESIDENT") && row.eligible())) {
            blockers.add("Chưa có Chủ nhiệm đủ điều kiện cho nhiệm kỳ mới.");
        }
        management.appointments().stream().filter(row -> !row.eligible()).forEach(row -> blockers.add(row.person().fullName() + ": " + row.ineligibleReason()));
        if ((int) counts.get("pending") > 0) blockers.add("Còn " + counts.get("pending") + " mục bàn giao chờ xác nhận.");
        blockers.add("Việc xác nhận và hoàn tất bàn giao hiện chưa khả dụng.");
        return new HandoverDetailResponse(id, management.fromTerm(), management.toTerm(), handover.getStatus(),
            handover.getCreatedAt(), new PersonName(handover.getStartedBy(), handover.getActorName()), null, null,
            management.appointments(), management.departmentOptions(), counts,
            blockers, null,
            management.allowedActions().stream().filter(action -> !action.equals("VIEW_HANDOVER")).toList(),
            handover.getVersion(), Map.of("total", 0, "byKind", actionKinds));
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
        var rows = catalogue.sync(handover, HandoverService.view(service.term(clubId, handover.getFromTermId()))).stream()
            .filter(item -> chosen == null || item.getKind() == chosen)
            .filter(item -> status == null || item.getStatus().equals(status)).map(HandoverItemResponse::from).toList();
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
