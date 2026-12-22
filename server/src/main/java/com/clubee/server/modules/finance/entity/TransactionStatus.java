package com.clubee.server.modules.finance.entity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum TransactionStatus {

	PROPOSED, APPROVED, POSTED, REJECTED, WITHDRAWN, CANCELLED;

	public static final Set<TransactionStatus> PENDING = Collections.unmodifiableSet(EnumSet.of(PROPOSED, APPROVED));

}
