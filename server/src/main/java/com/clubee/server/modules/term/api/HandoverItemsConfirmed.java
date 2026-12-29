package com.clubee.server.modules.term.api;

import java.util.List;
import java.util.UUID;

public record HandoverItemsConfirmed(UUID clubId, UUID handoverId, UUID actorId, String reason,
    List<Item> items, List<UUID> recipients) {
    public HandoverItemsConfirmed {
        items = List.copyOf(items);
        recipients = List.copyOf(recipients);
    }

    public record Item(UUID id, String title, String previousStatus, UUID eventLeadId) {
    }
}
