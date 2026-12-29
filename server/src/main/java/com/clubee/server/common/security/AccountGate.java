package com.clubee.server.common.security;

import java.util.UUID;

public interface AccountGate {

	boolean isActive(UUID accountId);

}
