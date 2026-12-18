package com.clubee.server.modules.finance.entity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum FinanceCategory {

	MEMBER_DUES, SPONSORSHIP, EVENT_REVENUE, OTHER_INCOME, EQUIPMENT, VENUE, PRINTING, FOOD, TRAVEL, OTHER_EXPENSE,
	REFUND, FUND_TRANSFER, CO_HOST_SHARE;

	public static final Set<FinanceCategory> INCOME = Collections.unmodifiableSet(
		EnumSet.of(MEMBER_DUES, SPONSORSHIP, EVENT_REVENUE, OTHER_INCOME));

	public static final Set<FinanceCategory> ADVANCE = Collections.unmodifiableSet(
		EnumSet.of(EQUIPMENT, VENUE, PRINTING, FOOD, TRAVEL, OTHER_EXPENSE));

	public static final Set<FinanceCategory> EXPENSE = Collections.unmodifiableSet(
		EnumSet.of(EQUIPMENT, VENUE, PRINTING, FOOD, TRAVEL, OTHER_EXPENSE, REFUND));

}
