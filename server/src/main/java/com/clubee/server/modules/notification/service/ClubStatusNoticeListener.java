package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.club.api.ClubStatusChanged;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ClubStatusNoticeListener {

	private static final Map<String, String> TITLES = Map.of("SUSPENDED", "%s tạm ngừng hoạt động", "ACTIVE",
		"%s hoạt động trở lại", "DISSOLVED", "%s đã giải thể");

	private final MembershipQuery membershipQuery;

	private final Notifier notifier;

	@EventListener
	void tellMembers(ClubStatusChanged change) {
		List<UUID> members = membershipQuery.findByStatuses(change.clubId(), MemberStatus.ROSTER).stream()
			.map(MembershipView::accountId)
			.toList();
		notifier.notify(members, new Notice(change.clubId(), NotificationCategory.MEMBERSHIP,
			TITLES.get(change.to()).formatted(change.clubName()), "Lý do: " + change.reason(),
			NotificationTarget.club(change.clubId()), change.actorId()));
	}

}
