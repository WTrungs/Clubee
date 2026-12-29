package com.clubee.server.modules.asset.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface MemberLoans {

	List<MemberLoan> onLoanOf(UUID clubId, UUID borrowerId);

	Map<UUID, MemberLoan> find(Collection<UUID> clubIds, Collection<UUID> loanIds);

	void rejectPendingOf(UUID clubId, UUID borrowerId, UUID actorId, String reason);

}
