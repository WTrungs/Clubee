package com.clubee.server.modules.account.service;

import com.clubee.server.modules.account.entity.AccountToken;
import com.clubee.server.modules.account.entity.TokenPurpose;
import com.clubee.server.modules.account.repository.AccountTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountTokenService {

	static final Duration MAIL_COOLDOWN = Duration.ofSeconds(60);

	private static final int TOKEN_BYTES = 32;

	private final AccountTokenRepository repository;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	@Transactional
	public String issue(UUID accountId, TokenPurpose purpose, String newEmail, Duration lifetime) {
		revokeOpen(accountId, purpose);
		byte[] bytes = new byte[TOKEN_BYTES];
		random.nextBytes(bytes);
		String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		Instant expiresAt = lifetime == null ? null : clock.instant().plus(lifetime);
		repository.save(AccountToken.issue(accountId, purpose, hash(raw), newEmail, expiresAt));
		return raw;
	}

	@Transactional(readOnly = true)
	public Optional<AccountToken> find(String raw) {
		return repository.findByTokenHash(hash(raw));
	}

	@Transactional(readOnly = true)
	public boolean issuedWithin(UUID accountId, TokenPurpose purpose, Duration window) {
		Instant threshold = clock.instant().minus(window);
		return repository.findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(accountId, purpose)
			.stream()
			.anyMatch(token -> token.getCreatedAt().isAfter(threshold));
	}

	@Transactional(readOnly = true)
	public Optional<String> pendingEmail(UUID accountId) {
		return repository.findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(accountId, TokenPurpose.CHANGE_EMAIL)
			.stream()
			.filter(token -> !token.isExpired(clock.instant()))
			.map(AccountToken::getNewEmail)
			.findFirst();
	}

	@Transactional
	public void revokeOpen(UUID accountId, TokenPurpose purpose) {
		Instant now = clock.instant();
		repository.findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(accountId, purpose)
			.forEach(token -> token.revoke(now));
	}

	static String hash(String raw) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
