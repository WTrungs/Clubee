package com.clubee.server.modules.account.api;

import java.util.List;
import java.util.UUID;

public interface ClubMembershipSummaryProvider {

	List<ClubMembershipSummary> membershipsOf(UUID accountId);

}
