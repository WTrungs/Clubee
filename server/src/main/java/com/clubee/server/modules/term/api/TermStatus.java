package com.clubee.server.modules.term.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum TermStatus {

	PREPARING, RUNNING, HANDING_OVER, CLOSED;

	public static final Set<TermStatus> CURRENT = Collections.unmodifiableSet(EnumSet.of(RUNNING, HANDING_OVER));

}
