package com.clubee.server.modules.account.dto;

import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminAccountView(UUID id, String fullName, String email, AccountStatus status, AccountType accountType,
		Instant createdAt, Instant lastLoginAt, int clubCount, String lockReason, Instant lockedAt,
		List<String> allowedActions, long version) {
}
