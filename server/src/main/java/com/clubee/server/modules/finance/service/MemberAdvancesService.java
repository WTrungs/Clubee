package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.api.MemberAdvance;
import com.clubee.server.modules.finance.api.MemberAdvances;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberAdvancesService implements MemberAdvances {

	private final AdvanceRepository advances;

	@Override
	@Transactional(readOnly = true)
	public List<MemberAdvance> openOf(UUID clubId, UUID requesterId) {
		return advances.findByClubIdAndRequesterIdAndStatusIn(clubId, requesterId, AdvanceStatus.OPEN).stream()
			.sorted(Comparator.comparing(Advance::getSettleBy).thenComparing(Advance::getId))
			.map(advance -> new MemberAdvance(advance.getId(), advance.getPurpose(), advance.getAmount()))
			.toList();
	}

}
