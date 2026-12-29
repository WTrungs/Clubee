package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.asset.api.MemberLoan;
import com.clubee.server.modules.asset.api.MemberLoans;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberLoansService implements MemberLoans {

	private final AssetLoanRepository loans;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<MemberLoan> onLoanOf(UUID clubId, UUID borrowerId) {
		return loans.findFiltered(clubId, borrowerId, AssetLoanStatus.ON_LOAN, null).stream()
			.sorted(Comparator.comparing(AssetLoan::getDueOn).thenComparing(AssetLoan::getId))
			.map(this::toLoan)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, MemberLoan> find(Collection<UUID> clubIds, Collection<UUID> loanIds) {
		return loanIds.isEmpty() ? Map.of() : loans.findByClubIdInAndIdIn(clubIds, loanIds).stream()
			.map(this::toLoan)
			.collect(Collectors.toMap(MemberLoan::id, Function.identity()));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void rejectPendingOf(UUID clubId, UUID borrowerId, UUID actorId, String reason) {
		Instant now = Instant.now(clock);
		loans.findFiltered(clubId, borrowerId, AssetLoanStatus.PENDING, null).forEach(loan -> {
			loan.reject(actorId, now, reason);
			loans.saveAndFlush(loan);
		});
	}

	private MemberLoan toLoan(AssetLoan loan) {
		return new MemberLoan(loan.getId(), loan.getAssetName(), loan.getQuantity(), loan.getDueOn(),
			loan.getStatus() == AssetLoanStatus.ON_LOAN, loan.isOverdue(LocalDate.now(clock)));
	}

}
