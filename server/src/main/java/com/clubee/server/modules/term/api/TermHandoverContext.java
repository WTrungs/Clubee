package com.clubee.server.modules.term.api;

import java.util.UUID;

public interface TermHandoverContext {
    boolean hasPermission(UUID clubId, UUID accountId, String permission);
}
