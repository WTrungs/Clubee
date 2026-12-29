package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.api.EventFundState;
import com.clubee.server.modules.finance.api.EventFunds;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventFundService implements EventFunds {

	private final FundRepository fundRepository;

	private final AdvanceRepository advanceRepository;

	@Override
	@Transactional
	public void ensure(UUID clubId, UUID eventId) {
		if (fundRepository.findByEventId(eventId).isEmpty()) {
			fundRepository.saveAndFlush(Fund.event(clubId, eventId));
		}
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<EventFundState> find(UUID eventId) {
		return fundRepository.findByEventId(eventId)
			.map(fund -> new EventFundState(fund.getId(), fund.getStatus().name(), !fund.isOpen(),
				advanceRepository.countByFundIdAndStatusIn(fund.getId(), AdvanceStatus.OPEN)));
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> unsettledEventIds(UUID clubId) {
		return fundRepository.findByClubIdAndStatus(clubId, FundStatus.OPEN).stream()
			.filter(fund -> !fund.isGeneral())
			.map(Fund::getEventId)
			.collect(Collectors.toSet());
	}

}
