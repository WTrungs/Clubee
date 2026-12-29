package com.clubee.server.modules.notification.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "notification_recipient")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationRecipient extends BaseEntity {

	@Column(name = "notification_id", nullable = false, updatable = false)
	private UUID notificationId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "read_at")
	private Instant readAt;

	@Column(nullable = false, updatable = false)
	private boolean email;

	@Column(nullable = false, updatable = false)
	private boolean push;

	public static NotificationRecipient of(UUID notificationId, UUID accountId, boolean email, boolean push) {
		NotificationRecipient recipient = new NotificationRecipient();
		recipient.notificationId = notificationId;
		recipient.accountId = accountId;
		recipient.email = email;
		recipient.push = push;
		return recipient;
	}

	public boolean markRead(Instant at) {
		if (readAt != null) {
			return false;
		}
		readAt = at;
		return true;
	}

}
