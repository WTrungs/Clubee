package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import com.clubee.server.modules.attendance.entity.RecurrenceFrequency;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SessionNotices {

	private final Notifier notifier;

	private final SessionGuard guard;

	void created(Session session, UUID actorId) {
		send(audienceOf(session), session, "Buổi sinh hoạt mới: " + session.getTitle(),
			whenAndWhere(session), actorId);
	}

	void seriesCreated(List<Session> sessions, RecurrenceFrequency frequency, UUID actorId) {
		Session first = sessions.getFirst();
		String every = frequency == RecurrenceFrequency.WEEKLY ? "hằng tuần" : "hằng tháng";
		send(audienceOf(first), first, "Chuỗi buổi sinh hoạt mới: " + first.getTitle(),
			sessions.size() + " buổi " + every + " từ " + DateText.date(first.getStartAt()) + " đến "
				+ DateText.date(sessions.getLast().getStartAt()) + ", bắt đầu lúc " + DateText.time(first.getStartAt())
				+ " tại " + first.getLocation() + ".",
			actorId);
	}

	void moved(Session session, UUID actorId) {
		send(audienceOf(session), session, "Buổi sinh hoạt đổi giờ hoặc địa điểm: " + session.getTitle(),
			"Lịch mới: " + whenAndWhere(session), actorId);
	}

	void cancelled(Session session, UUID actorId) {
		send(audienceOf(session), session, "Buổi sinh hoạt bị hủy: " + session.getTitle(),
			rangeOf(session) + ". Lý do: " + session.getCancelReason(), actorId);
	}

	void promoted(Session session, UUID accountId, UUID actorId) {
		send(List.of(accountId), session, "Bạn đã được nhận chỗ: " + session.getTitle(),
			"Một chỗ vừa trống nên bạn được đôn từ danh sách chờ.", actorId);
	}

	void absenceRequested(Session session, AbsenceRequest request) {
		send(guard.absenceReviewersOf(session), session, "Đơn xin phép vắng: " + session.getTitle(),
			guard.fullNameOf(request.getAccountId()) + ": " + request.getReason(), request.getAccountId());
	}

	void absenceDecided(Session session, AbsenceRequest request) {
		boolean approved = request.getStatus() == AbsenceRequestStatus.APPROVED;
		send(List.of(request.getAccountId()), session,
			(approved ? "Đơn xin phép đã được duyệt: " : "Đơn xin phép bị từ chối: ") + session.getTitle(),
			approved ? "Bạn được ghi Vắng có phép ở buổi " + rangeOf(session) + "."
				: "Lý do: " + request.getDecisionNote(),
			request.getDecidedBy());
	}

	private Collection<UUID> audienceOf(Session session) {
		return guard.workingMemberIds(session.getClubId());
	}

	private void send(Collection<UUID> recipients, Session session, String title, String body, UUID actorId) {
		notifier.notify(recipients, new Notice(session.getClubId(), NotificationCategory.SESSION, title, body,
			NotificationTarget.session(session.getClubId(), session.getId()), actorId));
	}

	private static String whenAndWhere(Session session) {
		return rangeOf(session) + " tại " + session.getLocation() + ".";
	}

	private static String rangeOf(Session session) {
		return DateText.range(session.getStartAt(), session.getEndAt());
	}

}
