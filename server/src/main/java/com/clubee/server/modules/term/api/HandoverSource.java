package com.clubee.server.modules.term.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record HandoverSource(HandoverItemKind kind, UUID refId, String title, HandoverPayload payload,
    List<Revision> revisions, String sortKey) {
    public HandoverSource {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(refId);
        Objects.requireNonNull(title);
        Objects.requireNonNull(payload);
        revisions = revisions.stream().sorted(java.util.Comparator.comparing(Revision::id)).toList();
        Objects.requireNonNull(sortKey);
    }
    public record Revision(String id, long version, String detail) {
    }
}
