package com.clubee.server.modules.club.api;

import java.util.Set;
import java.util.UUID;

public interface ClubActionSource {

	/** Người gọi đã được kiểm tra là thành viên vào được CLB. */
	Set<ScopedClubAction> actionsOf(UUID clubId, UUID accountId);

}
