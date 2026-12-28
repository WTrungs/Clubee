package com.clubee.server.modules.asset.service;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.asset.api.LoanAttentionQuery;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class LoanAttentionService implements LoanAttentionQuery {

	private final AssetLoanRepository loans;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, Integer> countFor(Collection<ClubStanding> runningClubs) {
		Set<UUID> managed = ClubStanding.clubsHolding(runningClubs, Permission.AST_01);
		return managed.isEmpty() ? Map.of() : ClubCount.byClub(loans.countPendingByClub(managed));
	}

}
