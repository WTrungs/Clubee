package com.clubee.server.modules.mail.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "mail_outbox")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxMail extends BaseEntity {

	private static final List<Duration> RETRY_DELAYS = List.of(
		Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

	private static final int MAX_ERROR_LENGTH = 500;

	@Column(nullable = false, length = 254)
	private String recipient;

	@Column(nullable = false, length = 200)
	private String subject;

	@Column(columnDefinition = "text")
	private String body;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MailStatus status;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "next_attempt_at", nullable = false)
	private Instant nextAttemptAt;

	@Column(name = "sent_at")
	private Instant sentAt;

	@Column(name = "last_error", length = MAX_ERROR_LENGTH)
	private String lastError;

	public static OutboxMail pending(String recipient, String subject, String body, Instant now) {
		OutboxMail mail = new OutboxMail();
		mail.recipient = recipient;
		mail.subject = subject;
		mail.body = body;
		mail.status = MailStatus.PENDING;
		mail.nextAttemptAt = now;
		return mail;
	}

	public void markSent(Instant at) {
		attempts++;
		status = MailStatus.SENT;
		sentAt = at;
		body = null;
	}

	public void markFailed(Instant at, String error) {
		attempts++;
		lastError = error == null || error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
		if (attempts > RETRY_DELAYS.size()) {
			status = MailStatus.FAILED;
			body = null;
		}
		else {
			nextAttemptAt = at.plus(RETRY_DELAYS.get(attempts - 1));
		}
	}

}
