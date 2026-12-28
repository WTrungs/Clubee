package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberNotices {

	private static final String LEAVE_TAB = "leave";

	private final Notifier notifier;

	private final ClubAccess access;

	void requestApproved(ClubMembershipPolicy club, UUID accountId, UUID actorId) {
		send(List.of(accountId), club, "Yêu cầu gia nhập " + club.name() + " đã được duyệt", null,
			NotificationTarget.club(club.clubId()), actorId);
	}

	void requestRejected(ClubMembershipPolicy club, UUID accountId, String reason, UUID actorId) {
		send(List.of(accountId), club, "Yêu cầu gia nhập " + club.name() + " bị từ chối", because(reason),
			NotificationTarget.directory(), actorId);
	}

	void removed(ClubMembershipPolicy club, UUID accountId, String reason, UUID actorId) {
		send(List.of(accountId), club, "Bạn đã bị đưa ra khỏi " + club.name(), because(reason), null, actorId);
	}

	void transferred(ClubMembershipPolicy club, Collection<UUID> accountIds, String department, UUID actorId) {
		send(accountIds, club, "Ban chính của bạn ở " + club.name() + " chuyển sang Ban " + department, null,
			NotificationTarget.structure(club.clubId()), actorId);
	}

	void leaveRequested(ClubMembershipPolicy club, String fullName, String reason, UUID actorId) {
		toManagers(club, fullName + " xin tạm nghỉ", because(reason), LEAVE_TAB, actorId);
	}

	void returned(ClubMembershipPolicy club, String fullName, UUID actorId) {
		toManagers(club, fullName + " đã quay lại sinh hoạt", null, null, actorId);
	}

	void resigned(ClubMembershipPolicy club, Collection<UUID> managers, String fullName, String reason,
		UUID actorId) {
		send(managers, club, fullName + " đã rời " + club.name(), because(reason),
			NotificationTarget.members(club.clubId(), null), actorId);
	}

	void leaveApproved(ClubMembershipPolicy club, UUID accountId, UUID actorId) {
		send(List.of(accountId), club, "Yêu cầu tạm nghỉ ở " + club.name() + " đã được duyệt", null,
			NotificationTarget.members(club.clubId(), null), actorId);
	}

	void leaveRejected(ClubMembershipPolicy club, UUID accountId, String note, UUID actorId) {
		send(List.of(accountId), club, "Yêu cầu tạm nghỉ ở " + club.name() + " chưa được chấp nhận", because(note),
			NotificationTarget.members(club.clubId(), null), actorId);
	}

	void appointed(ClubMembershipPolicy club, UUID accountId, String title, UUID actorId) {
		notifier.notify(List.of(accountId), new Notice(club.clubId(), NotificationCategory.POSITION,
			"Bạn được gán chức " + title, null, NotificationTarget.structure(club.clubId()), actorId));
	}

	Collection<UUID> managersOf(UUID clubId) {
		return access.holdersOf(clubId, Permission.MEM_05, AccessScope.club());
	}

	private void toManagers(ClubMembershipPolicy club, String title, String body, String tab, UUID actorId) {
		send(managersOf(club.clubId()), club, title, body, NotificationTarget.members(club.clubId(), tab), actorId);
	}

	private void send(Collection<UUID> recipients, ClubMembershipPolicy club, String title, String body,
		NotificationTarget target, UUID actorId) {
		notifier.notify(recipients,
			new Notice(club.clubId(), NotificationCategory.MEMBERSHIP, title, body, target, actorId));
	}

	private static String because(String reason) {
		return "Lý do: " + reason;
	}

}
