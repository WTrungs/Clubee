package com.clubee.server.modules.account.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "account_token")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountToken extends BaseEntity {

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 30)
	private TokenPurpose purpose;

	@Column(name = "token_hash", nullable = false, updatable = false, length = 64)
	private String tokenHash;

	@Column(name = "new_email", updatable = false, length = 254)
	private String newEmail;

	@Column(name = "expires_at", updatable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	public static AccountToken issue(UUID accountId, TokenPurpose purpose, String tokenHash, String newEmail,
			Instant expiresAt) {
		AccountToken token = new AccountToken();
		token.accountId = accountId;
		token.purpose = purpose;
		token.tokenHash = tokenHash;
		token.newEmail = newEmail;
		token.expiresAt = expiresAt;
		return token;
	}

	public boolean isOpen() {
		return usedAt == null && revokedAt == null;
	}

	public boolean isExpired(Instant now) {
		return expiresAt != null && !expiresAt.isAfter(now);
	}

	public void use(Instant at) {
		usedAt = at;
	}

	public void revoke(Instant at) {
		revokedAt = at;
	}

}
