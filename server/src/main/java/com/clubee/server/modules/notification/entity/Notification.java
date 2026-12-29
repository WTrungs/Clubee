package com.clubee.server.modules.notification.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "notification")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseEntity {

	@Column(name = "club_id", updatable = false)
	private UUID clubId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10, updatable = false)
	private NotificationKind kind;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20, updatable = false)
	private NotificationCategory category;

	@Column(nullable = false, updatable = false)
	private String title;

	@Column(nullable = false, updatable = false)
	private String body;

	@Column(name = "sender_id", updatable = false)
	private UUID senderId;

	@Enumerated(EnumType.STRING)
	@Column(name = "target_type", length = 20, updatable = false)
	private NotificationTargetType targetType;

	@Column(name = "target_club_id", updatable = false)
	private UUID targetClubId;

	@Column(name = "target_id", updatable = false)
	private String targetId;

	@Column(name = "send_email", nullable = false, updatable = false)
	private boolean sendEmail;

	@Enumerated(EnumType.STRING)
	@Column(name = "audience_kind", length = 20, updatable = false)
	private AnnouncementAudienceKind audienceKind;

	@Column(name = "audience_scope_id", updatable = false)
	private UUID audienceScopeId;

	@Column(name = "audience_label", updatable = false)
	private String audienceLabel;

	@Column(name = "pinned_at")
	private Instant pinnedAt;

	@Column(name = "pinned_by")
	private UUID pinnedBy;

	public static Notification system(Notice notice) {
		Notification notification = of(notice);
		notification.kind = NotificationKind.SYSTEM;
		return notification;
	}

	public static Notification manual(Notice notice, boolean sendEmail, AnnouncementAudienceKind audienceKind,
		UUID audienceScopeId, String audienceLabel) {
		Notification notification = of(notice);
		notification.kind = NotificationKind.MANUAL;
		notification.senderId = Objects.requireNonNull(notice.actorId(), "actorId");
		notification.sendEmail = sendEmail;
		notification.audienceKind = audienceKind;
		notification.audienceScopeId = audienceScopeId;
		notification.audienceLabel = audienceLabel;
		return notification;
	}

	public NotificationTarget target() {
		return targetType == null ? null : new NotificationTarget(targetType, targetClubId, targetId);
	}

	public boolean isManual() {
		return kind == NotificationKind.MANUAL;
	}

	public boolean isPinned() {
		return pinnedAt != null;
	}

	public void pin(UUID accountId, Instant at) {
		pinnedAt = at;
		pinnedBy = accountId;
	}

	public void unpin() {
		pinnedAt = null;
		pinnedBy = null;
	}

	private static Notification of(Notice notice) {
		Notification notification = new Notification();
		notification.clubId = notice.clubId();
		notification.category = notice.category();
		notification.title = notice.title();
		notification.body = notice.body();
		NotificationTarget target = notice.target();
		if (target != null) {
			notification.targetType = target.type();
			notification.targetClubId = target.clubId();
			notification.targetId = target.id();
		}
		return notification;
	}

}
