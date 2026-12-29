package com.clubee.server.modules.term.api;

import java.util.UUID;

public interface HandoverLeadTransfer {
    void replace(UUID clubId, UUID eventId, UUID expectedLead, UUID newLead, UUID actorId);
}
