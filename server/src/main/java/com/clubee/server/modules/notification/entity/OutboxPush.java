package com.clubee.server.modules.notification.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "push_outbox")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxPush extends BaseEntity {

	private static final List<Duration> RETRY_DELAYS = List.of(
		Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

	private static final int MAX_ERROR_LENGTH = 100;

	@Column(name = "notification_id", nullable = false, updatable = false)
	private UUID notificationId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "device_token_id", nullable = false, updatable = false)
	private UUID deviceTokenId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PushStatus status;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "next_attempt_at", nullable = false)
	private Instant nextAttemptAt;

	@Column(name = "sent_at")
	private Instant sentAt;

	@Column(name = "last_error", length = MAX_ERROR_LENGTH)
	private String lastError;

	public void markSent(Instant at) {
		attempts++;
		status = PushStatus.SENT;
		sentAt = at;
	}

	public void markRetry(Instant at, String error, Duration retryAfter) {
		if (attempts >= RETRY_DELAYS.size()) {
			markFailed(error);
			return;
		}
		Duration delay = RETRY_DELAYS.get(attempts);
		attempts++;
		lastError = shorten(error);
		nextAttemptAt = at.plus(delay.compareTo(retryAfter) >= 0 ? delay : retryAfter);
	}

	public void markFailed(String error) {
		attempts++;
		status = PushStatus.FAILED;
		lastError = shorten(error);
	}

	public void markSkipped() {
		status = PushStatus.SKIPPED;
	}

	private static String shorten(String error) {
		return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
	}

}
