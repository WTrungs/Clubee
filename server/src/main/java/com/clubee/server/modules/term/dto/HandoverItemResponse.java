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
    HandoverItem.LeadDecision eventLead, String note, PersonName confirmedBy, Instant confirmedAt, Substitute substitute,
    List<String> allowedActions, long version, boolean actionRequired) {
    public record Substitute(PersonName by, String reason) {
    }

    public static HandoverItemResponse from(HandoverItem item) {
        return from(item, List.of());
    }

    public static HandoverItemResponse from(HandoverItem item, List<String> actions) {
        var payload = item.getPayload();
        var confirmation = item.getConfirmation();
        return new HandoverItemResponse(item.getId(), item.getKind(), item.getStatus(), item.getTitle(),
            payload.fund(), payload.advance(), payload.event(), payload.task(), payload.documents(), payload.assets(),
            confirmation == null ? null : confirmation.eventLead(), item.getNote(),
            confirmation == null ? null : confirmation.by(), confirmation == null ? null : confirmation.at(),
            confirmation == null || confirmation.reason() == null ? null : new Substitute(confirmation.by(), confirmation.reason()),
            actions, item.getVersion(), "PENDING".equals(item.getStatus()) && actions.contains("CONFIRM"));
    }
}
