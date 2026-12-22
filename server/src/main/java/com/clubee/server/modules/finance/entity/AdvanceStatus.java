package com.clubee.server.modules.finance.entity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum AdvanceStatus {

	PROPOSED, APPROVED, DISBURSED, PARTIALLY_SETTLED, SETTLED, REJECTED;

	public static final Set<AdvanceStatus> HELD = Collections.unmodifiableSet(EnumSet.of(DISBURSED,
		PARTIALLY_SETTLED));

	public static final Set<AdvanceStatus> OPEN = Collections.unmodifiableSet(EnumSet.of(PROPOSED, APPROVED,
		DISBURSED, PARTIALLY_SETTLED));

}
