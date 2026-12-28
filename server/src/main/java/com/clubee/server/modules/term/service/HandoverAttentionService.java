package com.clubee.server.modules.term.service;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.term.api.HandoverAttentionQuery;
import com.clubee.server.modules.term.entity.Handover;
import com.clubee.server.modules.term.repository.HandoverItemRepository;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverAttentionService implements HandoverAttentionQuery {

	private final HandoverRepository handovers;

	private final HandoverItemRepository items;

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, Integer> countFor(UUID accountId, Collection<UUID> activeClubIds) {
		if (activeClubIds.isEmpty()) {
			return Map.of();
		}
		List<UUID> incoming = handovers.findByClubIdInAndStatus(activeClubIds, "OPEN").stream()
			.filter(handover -> HandoverConfirmationPolicy.appointed(handover, accountId))
			.map(Handover::getId)
			.toList();
		return incoming.isEmpty() ? Map.of() : ClubCount.byClub(items.countPendingByClub(incoming));
	}

}
