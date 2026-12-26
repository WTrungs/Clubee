package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.api.HandoverItemKind;
import com.clubee.server.modules.term.api.HandoverPayload.*;
import com.clubee.server.modules.term.entity.HandoverItem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record HandoverItemResponse(UUID id, HandoverItemKind kind, String status, String title,
    FundInfo fund, AdvanceInfo advance, EventInfo event, TaskInfo task, DocumentsInfo documents, AssetsInfo assets,
    Object eventLead, String note, PersonName confirmedBy, Instant confirmedAt, Object substitute,
    List<String> allowedActions, long version, boolean actionRequired) {
    public static HandoverItemResponse from(HandoverItem item) {
        var payload = item.getPayload();
        return new HandoverItemResponse(item.getId(), item.getKind(), item.getStatus(), item.getTitle(),
            payload.fund(), payload.advance(), payload.event(), payload.task(), payload.documents(), payload.assets(),
            null, item.getNote(), null, null, null, List.of(), item.getVersion(), false);
    }
}
