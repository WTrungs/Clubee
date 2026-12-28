package com.clubee.server.modules.notification.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.OrgPositionChanged;
import com.clubee.server.modules.org.api.OrgRoleChanged;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
class OrgChangeNoticeListener {
	private final Notifier notifier;

	@TransactionalEventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void positionChanged(OrgPositionChanged change) {
		boolean granted = "GRANT_ROLE".equals(change.action());
		var target = change.eventId() == null
			? new NotificationTarget(NotificationTargetType.STRUCTURE, change.clubId(), null)
			: NotificationTarget.event(change.clubId(), change.eventId());
		try {
			notifier.notify(List.of(change.recipientId()), new Notice(change.clubId(), NotificationCategory.POSITION,
				granted ? "Bạn được gán chức vụ" : "Chức vụ của bạn đã được thu hồi",
				"Chức vụ " + change.roleName() + (granted ? " có hiệu lực từ " : " kết thúc từ ")
					+ DateText.date(change.effectiveOn()) + ".", target, change.actorId()));
		} catch (RuntimeException error) {
			log.error("Position notification failed ({})", error.getClass().getSimpleName());
		}
	}

	@TransactionalEventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void roleChanged(OrgRoleChanged change) {
		var recipients = change.recipients().stream().distinct().toList();
		if (recipients.isEmpty()) return;
		try {
			notifier.notify(recipients, new Notice(change.clubId(), NotificationCategory.POSITION,
				"Vai trò của bạn đã thay đổi", "Vai trò " + change.roleName() + " đã được cập nhật.",
				new NotificationTarget(NotificationTargetType.ROLES, change.clubId(), null), change.actorId()));
		} catch (RuntimeException error) {
			log.error("Role notification failed ({})", error.getClass().getSimpleName());
		}
	}
}
