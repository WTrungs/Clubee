package com.clubee.server.modules.notification.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.term.api.TermExtended;
import com.clubee.server.modules.term.api.TermExtensionContext;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
class TermExtensionNoticeListener {
	private final Notifier notifier;

	@TransactionalEventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void notifyHolders(TermExtended change) {
		String day = DateText.date(change.toEndOn());
		var titles = change.positions().stream().collect(Collectors.groupingBy(TermExtensionContext.MovedPosition::accountId,
			Collectors.mapping(TermExtensionContext.MovedPosition::title, Collectors.joining(", "))));
		try {
			titles.forEach((accountId, names) -> notifier.notify(List.of(accountId), new Notice(change.clubId(),
				NotificationCategory.TERM, change.termName() + " được gia hạn tới " + day,
				"Chức vụ " + names + " của bạn dời hạn tới " + day + ". Lý do: " + change.reason(),
				new NotificationTarget(NotificationTargetType.TERM, change.clubId(), null), change.actorId())));
		} catch (RuntimeException error) {
			log.error("Term extension notification failed for term {} ({})", change.termId(), error.getClass().getSimpleName());
		}
	}
}
