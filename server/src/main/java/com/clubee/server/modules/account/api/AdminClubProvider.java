package com.clubee.server.modules.account.api;

import java.util.List;
import java.util.UUID;

public interface AdminClubProvider {
	List<AdminClubView> list();
	List<AdminMembership> membershipsOf(UUID accountId);
}
