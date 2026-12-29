package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.api.FinanceAttention;
import com.clubee.server.modules.finance.api.FinanceAttentionQuery;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class FinanceAttentionService implements FinanceAttentionQuery {

	private static final Set<Permission> DECIDES_TRANSACTIONS = EnumSet.of(Permission.FIN_03, Permission.FIN_04,
		Permission.FIN_06);

	private static final Set<Permission> DECIDES_ADVANCES = EnumSet.of(Permission.FIN_08, Permission.FIN_09);

	private final FinanceTransactionRepository transactionRepository;

	private final AdvanceRepository advanceRepository;

	private final FundRepository fundRepository;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, FinanceAttention> countFor(UUID accountId, Collection<ClubStanding> runningClubs) {
		Set<UUID> transactionClubs = clubsDeciding(runningClubs, DECIDES_TRANSACTIONS);
		Set<UUID> advanceClubs = clubsDeciding(runningClubs, DECIDES_ADVANCES);
		List<FinanceTransaction> transactions = transactionClubs.isEmpty() ? List.of()
			: transactionRepository.findByClubIdInAndStatusIn(transactionClubs, TransactionStatus.PENDING);
		List<Advance> advances = advanceClubs.isEmpty() ? List.of()
			: advanceRepository.findByClubIdInAndStatusIn(advanceClubs, AdvanceStatus.OPEN);
		if (transactions.isEmpty() && advances.isEmpty()) {
			return Map.of();
		}
		Map<UUID, Fund> funds = fundRepository.findByIdIn(Stream.concat(
			transactions.stream().map(FinanceTransaction::getFundId), advances.stream().map(Advance::getFundId))
			.collect(Collectors.toSet())).stream()
			.collect(Collectors.toMap(Fund::getId, Function.identity()));
		Map<UUID, FinanceViewer> viewers = runningClubs.stream()
			.collect(Collectors.toMap(ClubStanding::clubId, standing -> viewerOf(standing, accountId)));
		return Stream.concat(
			transactions.stream()
				.filter(transaction -> FinanceActions.awaits(viewers.get(transaction.getClubId()), transaction,
					funds.get(transaction.getFundId())))
				.map(transaction -> funds.get(transaction.getFundId())),
			advances.stream()
				.filter(advance -> AdvanceActions.awaits(viewers.get(advance.getClubId()), advance,
					funds.get(advance.getFundId())))
				.map(advance -> funds.get(advance.getFundId())))
			.collect(Collectors.groupingBy(Fund::getClubId, Collectors.collectingAndThen(Collectors.toList(),
				FinanceAttentionService::tally)));
	}

	private static FinanceAttention tally(List<Fund> funds) {
		int general = (int) funds.stream().filter(Fund::isGeneral).count();
		return new FinanceAttention(general, funds.size() - general);
	}

	private static Set<UUID> clubsDeciding(Collection<ClubStanding> clubs, Set<Permission> permissions) {
		return ClubStanding.clubsWhere(clubs,
			standing -> !Collections.disjoint(standing.permissions(), permissions));
	}

	private static FinanceViewer viewerOf(ClubStanding standing, UUID accountId) {
		return new FinanceViewer(new ClubSnapshot(standing.clubId(), null, null, false), accountId, true,
			standing.permissions(), Set.of(), EventFundAccess.NONE);
	}

}
