package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.entity.Fund;
import java.util.Optional;

final class SettlementRules {

	private SettlementRules() {
	}

	static Optional<BusinessException> blockerOf(Fund fund, FundEvent event, long openAdvances, long pending) {
		if (fund.isGeneral() || event == null) {
			return Optional.of(new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.finance.settle.generalFund"));
		}
		if (!fund.isOpen()) {
			return Optional.of(new BusinessException(ErrorCode.FUND_SETTLED).withDetail("error.finance.settle.done"));
		}
		if (!event.ended() && !event.cancelled()) {
			return Optional.of(new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.finance.settle.eventRunning"));
		}
		if (openAdvances > 0) {
			return Optional.of(new BusinessException(ErrorCode.FUND_HAS_OPEN_ADVANCES, String.valueOf(openAdvances)));
		}
		if (pending > 0) {
			return Optional.of(new BusinessException(ErrorCode.FUND_HAS_PENDING, String.valueOf(pending)));
		}
		return Optional.empty();
	}

}
