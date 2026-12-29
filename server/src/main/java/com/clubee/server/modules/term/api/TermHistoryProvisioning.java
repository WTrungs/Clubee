package com.clubee.server.modules.term.api;

import java.util.UUID;

public interface TermHistoryProvisioning {

	void captureIfMissing(UUID clubId, UUID termId);

}
