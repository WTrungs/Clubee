package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.GeneralFundSource;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class ClubGeneralFund implements GeneralFundSource {

	private final GeneralFunds generalFunds;

	@Override
	public UUID generalFundIdOf(UUID clubId) {
		return generalFunds.ensure(clubId).getId();
	}

}
