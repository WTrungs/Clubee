package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.GeneralFundQuery;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class GeneralFundQueryService implements GeneralFundQuery {

	private final GeneralFunds generalFunds;

	@Override
	public UUID generalFundOf(UUID clubId) {
		return generalFunds.ensure(clubId).getId();
	}

}
