package com.clubee.server.modules.finance.api;

public record FinanceAttention(int generalFund, int eventFunds) {

	public static final FinanceAttention NONE = new FinanceAttention(0, 0);

}
