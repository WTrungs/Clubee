package com.clubee.server.modules.event.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventScheduleChange;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.entity.StaffSignupRequest;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EventNotices {

	private static final String PROMOTED = "Một chỗ vừa trống nên bạn được đôn từ danh sách chờ.";

	private final Notifier notifier;

	private final MailOutbox mailOutbox;

	private final ClubAccess clubAccess;

	private final EventGuard guard;

	private final EventStaffRepository staffRepository;

	void leadChosen(Event event, UUID actorId) {
		send(List.of(event.getLeadAccountId()), event, "Bạn được chọn làm Trưởng BTC " + event.getName(), null,
			actorId);
	}

	void cancelled(Event event, List<EventRegistration> registrations, String reason, UUID actorId) {
		Set<UUID> recipients = organizersOf(event);
		recipients.addAll(membersIn(registrations));
		String title = "Sự kiện " + event.getName() + " đã bị hủy";
		String body = "Lý do: " + reason;
		send(recipients, event, title, body, actorId);
		mailGuests(registrations, title, body);
	}

	void rescheduled(Event event, EventScheduleChange change, List<EventRegistration> registrations) {
		Set<UUID> seated = membersIn(registrations, EventRegistrationStatus.RECONFIRM_PENDING);
		Set<UUID> waiting = membersIn(registrations, EventRegistrationStatus.WAITLISTED);
		String deadline = change.getReconfirmDeadline() == null ? ""
			: DateText.dateTime(change.getReconfirmDeadline());
		rescheduled(seated, event, change,
			"Hãy xác nhận tham dự trước " + deadline + ", quá hạn thì đăng ký bị hủy. ");
		rescheduled(waiting, event, change, "Bạn vẫn giữ thứ tự trong danh sách chờ. ");
		Set<UUID> organizers = organizersOf(event);
		organizers.removeAll(seated);
		organizers.removeAll(waiting);
		rescheduled(organizers, event, change, seated.isEmpty() ? ""
			: seated.size() + " người giữ chỗ cần xác nhận lại trước " + deadline + ". ");
		mailGuests(registrations, "Sự kiện " + event.getName() + " đổi thời gian",
			"Thời gian mới: " + DateText.dateTime(event.getStartAt()) + ". Chỗ của bạn vẫn giữ nguyên.");
	}

	void promoted(Event event, EventRegistration registration) {
		String title = "Bạn đã được nhận chỗ: " + event.getName();
		if (registration.isGuest()) {
			mailGuests(List.of(registration), title,
				PROMOTED + " Mã tham dự: " + registration.getGuestCode() + ".");
			return;
		}
		send(List.of(registration.getAccountId()), event, title, PROMOTED, null);
	}

	void reconfirmExpired(Event event, EventRegistration registration) {
		Instant deadline = registration.getReconfirmDeadline() == null ? event.getStartAt()
			: registration.getReconfirmDeadline();
		send(Arrays.asList(registration.getAccountId()), event, "Đăng ký đã bị hủy: " + event.getName(),
			"Bạn chưa xác nhận tham dự trước hạn " + DateText.dateTime(deadline) + " sau khi sự kiện dời thời gian.",
			null);
	}

	void subcommitteeLeadChosen(Event event, EventSubcommittee subcommittee, UUID previousLeadId, String reason,
		UUID actorId) {
		if (subcommittee.getLeadAccountId().equals(previousLeadId)) {
			return;
		}
		String role = "Trưởng tiểu ban " + subcommittee.getName() + " của " + event.getName();
		if (previousLeadId != null) {
			send(List.of(previousLeadId), event, "Bạn thôi làm " + role, "Lý do: " + reason, actorId);
		}
		send(List.of(subcommittee.getLeadAccountId()), event, "Bạn được chọn làm " + role, null, actorId);
	}

	void staffAdded(Event event, EventSubcommittee subcommittee, UUID accountId, EventStaffKind kind, UUID actorId) {
		String name = subcommittee.getName();
		String title = switch (kind) {
			case MEMBER -> "Bạn được mời vào tiểu ban " + name + " của " + event.getName();
			case COLLABORATOR -> "Bạn được thêm làm cộng tác viên tiểu ban " + name + " của " + event.getName();
			case CO_HOST -> "Bạn được thêm vào tiểu ban " + name + " (đồng tổ chức) của " + event.getName();
		};
		send(List.of(accountId), event, title, null, actorId);
	}

	void signedUp(Event event, EventSubcommittee subcommittee, UUID actorId) {
		send(Arrays.asList(event.getLeadAccountId()), event,
			guard.fullNameOf(actorId) + " tự đăng ký vào tiểu ban " + subcommittee.getName(), null, actorId);
	}

	void signupOverQuota(Event event, EventSubcommittee subcommittee, String note, UUID actorId) {
		send(Arrays.asList(event.getLeadAccountId()), event,
			"Yêu cầu vào tiểu ban " + subcommittee.getName() + " vượt chỉ tiêu",
			guard.fullNameOf(actorId) + ": " + note, actorId);
	}

	void signupApproved(Event event, StaffSignupRequest request, String subcommitteeName, UUID actorId) {
		send(List.of(request.getAccountId()), event, "Trưởng BTC đã nhận bạn vào tiểu ban " + subcommitteeName, null,
			actorId);
	}

	void signupRejected(Event event, StaffSignupRequest request, String subcommitteeName, UUID actorId) {
		send(List.of(request.getAccountId()), event, "Yêu cầu vào tiểu ban " + subcommitteeName + " không được duyệt",
			"Lý do: " + request.getReason(), actorId);
	}

	void coHostInvited(Event event, EventCoHost invitation, UUID actorId) {
		toCoHostBoard(invitation, event.getClubName() + " mời CLB đồng tổ chức " + event.getName(),
			invitation.getMessage(), actorId);
	}

	void coHostStaffLeft(Event event, String fullName, String homeClubName, UUID actorId) {
		send(Arrays.asList(event.getLeadAccountId()), event, fullName + " thôi làm nhân sự " + event.getName(),
			"Người này đã rời " + homeClubName + " nên không còn là nhân sự CLB đồng tổ chức.", actorId);
	}

	void coHostRemoved(Event event, EventCoHost coHost, Collection<UUID> removedStaffIds, UUID actorId) {
		String reason = "Lý do: " + coHost.getRemoveReason();
		toCoHostBoard(coHost, coHost.getCoHostClubName() + " không còn đồng tổ chức " + event.getName(), reason,
			actorId);
		notifier.notify(removedStaffIds, new Notice(event.getClubId(), NotificationCategory.EVENT,
			"Bạn thôi làm nhân sự " + event.getName(),
			coHost.getCoHostClubName() + " không còn đồng tổ chức. " + reason, null, actorId));
	}

	void coHostDecided(Event event, EventCoHost invitation, UUID actorId) {
		boolean accepted = invitation.getStatus() == EventCoHostStatus.ACCEPTED;
		send(Arrays.asList(invitation.getInvitedBy(), event.getLeadAccountId()), event,
			invitation.getCoHostClubName() + (accepted ? " nhận lời" : " từ chối") + " đồng tổ chức " + event.getName(),
			accepted ? "Bạn có thể thêm thành viên của CLB này vào tiểu ban."
				: "Lý do: " + invitation.getDecisionNote(),
			actorId);
	}

	private void rescheduled(Collection<UUID> recipients, Event event, EventScheduleChange change, String note) {
		send(recipients, event, "Sự kiện dời thời gian: " + event.getName(),
			"Từ " + DateText.range(change.getOldStartAt(), change.getOldEndAt()) + " sang "
				+ DateText.range(change.getNewStartAt(), change.getNewEndAt()) + ". " + note + "Lý do: "
				+ change.getReason(),
			change.getActorId());
	}

	private void toCoHostBoard(EventCoHost coHost, String title, String body, UUID actorId) {
		UUID clubId = coHost.getCoHostClubId();
		notifier.notify(clubAccess.holdersOf(clubId, Permission.EVT_13, AccessScope.club()),
			new Notice(clubId, NotificationCategory.EVENT, title, body, NotificationTarget.eventShared(clubId),
				actorId));
	}

	private void send(Collection<UUID> recipients, Event event, String title, String body, UUID actorId) {
		notifier.notify(recipients, new Notice(event.getClubId(), NotificationCategory.EVENT, title, body,
			NotificationTarget.event(event.getClubId(), event.getId()), actorId));
	}

	private void mailGuests(List<EventRegistration> registrations, String subject, String body) {
		registrations.stream()
			.filter(registration -> registration.isGuest() && registration.getGuestEmail() != null)
			.forEach(guest -> mailOutbox.enqueue(new OutgoingMail(guest.getGuestEmail(), subject, body)));
	}

	private Set<UUID> organizersOf(Event event) {
		Set<UUID> ids = new LinkedHashSet<>();
		staffRepository.findByEventIdAndLeftAtIsNull(event.getId()).stream()
			.map(EventStaff::getAccountId)
			.forEach(ids::add);
		if (event.getLeadAccountId() != null) {
			ids.add(event.getLeadAccountId());
		}
		return ids;
	}

	private static Set<UUID> membersIn(List<EventRegistration> registrations, EventRegistrationStatus... statuses) {
		List<EventRegistrationStatus> wanted = List.of(statuses);
		Set<UUID> ids = new LinkedHashSet<>();
		registrations.stream()
			.filter(registration -> !registration.isGuest())
			.filter(registration -> wanted.isEmpty() || wanted.contains(registration.getStatus()))
			.map(EventRegistration::getAccountId)
			.forEach(ids::add);
		return ids;
	}

}
