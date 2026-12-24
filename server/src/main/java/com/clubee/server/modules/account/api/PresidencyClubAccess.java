package com.clubee.server.modules.account.api;

import java.util.UUID;

public interface PresidencyClubAccess {
	void requireWritable(UUID clubId);
}
