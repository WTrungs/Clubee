package com.clubee.server.modules.notification.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.dto.NotificationDetailResponse;
import com.clubee.server.modules.notification.dto.NotificationSummaryResponse;
import com.clubee.server.modules.notification.dto.PersonRefResponse;
import com.clubee.server.modules.notification.dto.UnreadCountResponse;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

	static final int PAGE_SIZE = 20;

	static final String UNKNOWN_CLUB = "CLB này";

	private static final Comparator<Entry> INBOX_ORDER = Comparator
		.comparing((Entry entry) -> entry.notification().getPinnedAt(),
			Comparator.nullsLast(Comparator.reverseOrder()))
		.thenComparing(entry -> entry.notification().getCreatedAt(), Comparator.reverseOrder())
		.thenComparing(entry -> entry.notification().getId(), Comparator.reverseOrder());

	private final NotificationRepository notificationRepository;

	private final NotificationRecipientRepository recipientRepository;

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	private final AccountDirectory accountDirectory;

	private final Map<AnnouncementAudienceKind, AnnouncementAudienceSource> sources;

	private final List<NotificationTargetGuard> guards;

	private final Clock clock;

	NotificationService(NotificationRepository notificationRepository,
		NotificationRecipientRepository recipientRepository, ClubQuery clubQuery, MembershipQuery membershipQuery,
		AccountDirectory accountDirectory, List<AnnouncementAudienceSource> sources,
		List<NotificationTargetGuard> guards, Clock clock) {
		this.notificationRepository = notificationRepository;
		this.recipientRepository = recipientRepository;
		this.clubQuery = clubQuery;
		this.membershipQuery = membershipQuery;
		this.accountDirectory = accountDirectory;
		this.sources = sources.stream().collect(Collectors.toMap(AnnouncementAudienceSource::kind,
			Function.identity()));
		this.guards = List.copyOf(guards);
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<NotificationSummaryResponse> list(UUID accountId, String category, String unread, String q,
		int page, int size) {
		Optional<NotificationCategory> only = Arrays.stream(NotificationCategory.values())
			.filter(value -> value.name().equals(category))
			.findFirst();
		if (category != null && !category.isEmpty() && only.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("validation.notification.category");
		}
		boolean unreadOnly = "true".equals(unread);
		String keyword = SearchText.normalize(q);
		List<Entry> inbox = inboxOf(accountId);
		Map<UUID, String> clubNames = clubNamesOf(inbox.stream().map(Entry::notification).toList());
		List<NotificationSummaryResponse> rows = inbox.stream()
			.filter(entry -> only.isEmpty() || entry.notification().getCategory() == only.get())
			.filter(entry -> !unreadOnly || entry.recipient().getReadAt() == null)
			.filter(entry -> keyword.isEmpty() || SearchText.normalize(entry.notification().getTitle() + " "
				+ clubNames.getOrDefault(entry.notification().getClubId(), "")).contains(keyword))
			.map(entry -> summaryOf(entry, clubNames))
			.toList();
		return Pages.slice(rows, page, size, PAGE_SIZE, Function.identity());
	}

	@Transactional(readOnly = true)
	public UnreadCountResponse unreadCount(UUID accountId) {
		return new UnreadCountResponse(recipientRepository.countByAccountIdAndReadAtIsNull(accountId));
	}

	@Transactional(readOnly = true)
	public NotificationDetailResponse get(UUID accountId, String notificationId) {
		Entry entry = own(accountId, notificationId);
		Notification notification = entry.notification();
		if (notification.isManual() && notification.getClubId() != null) {
			requireAudience(accountId, notification);
		}
		NotificationTarget target = notification.target();
		if (target != null) {
			for (NotificationTargetGuard guard : guards) {
				if (guard.types().contains(target.type())) {
					guard.denialOf(accountId, target).ifPresent(detailKey -> {
						throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
					});
				}
			}
		}
		PersonRefResponse sender = null;
		if (notification.getSenderId() != null) {
			PersonName name = accountDirectory.namesOf(List.of(notification.getSenderId()))
				.get(notification.getSenderId());
			sender = new PersonRefResponse(notification.getSenderId(), name == null ? "" : name.fullName());
		}
		return NotificationDetailResponse.of(summaryOf(entry, clubNamesOf(List.of(notification))),
			notification.getBody(), sender);
	}

	@Transactional
	public NotificationSummaryResponse markRead(UUID accountId, String notificationId) {
		Entry entry = own(accountId, notificationId);
		Notification notification = entry.notification();
		Entry read = entry;
		if (entry.recipient().getReadAt() == null) {
			recipientRepository.markRead(entry.recipient().getId(), Instant.now(clock));
			read = new Entry(notification, recipientRepository
				.findByNotificationIdAndAccountId(notification.getId(), accountId)
				.orElseThrow(NotificationService::notFound));
		}
		return summaryOf(read, clubNamesOf(List.of(notification)));
	}

	@Transactional
	public void markAllRead(UUID accountId) {
		recipientRepository.markAllRead(accountId, Instant.now(clock));
	}

	private void requireAudience(UUID accountId, Notification notification) {
		UUID clubId = notification.getClubId();
		AnnouncementAudienceKind kind = notification.getAudienceKind();
		boolean member = membershipQuery.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub)
			.isPresent();
		boolean inAudience = kind == null ? member : Optional.ofNullable(sources.get(kind))
			.map(source -> source.contains(clubId, notification.getAudienceScopeId(), accountId))
			.orElse(false);
		if (inAudience) {
			return;
		}
		if (!member && kind != AnnouncementAudienceKind.EVENT_STAFF) {
			String clubName = clubQuery.namesOf(List.of(clubId)).getOrDefault(clubId, UNKNOWN_CLUB);
			throw new BusinessException(ErrorCode.NOT_A_MEMBER).withDetail("error.notification.notMember", clubName);
		}
		String group = kind == AnnouncementAudienceKind.EVENT_STAFF ? "ban tổ chức sự kiện" : "ban";
		throw new BusinessException(ErrorCode.NOT_IN_AUDIENCE).withDetail("error.notification.notInAudience", group);
	}

	private Entry own(UUID accountId, String notificationId) {
		UUID id = QueryParams.uuid(notificationId).orElseThrow(NotificationService::notFound);
		NotificationRecipient recipient = recipientRepository.findByNotificationIdAndAccountId(id, accountId)
			.orElseThrow(NotificationService::notFound);
		Notification notification = notificationRepository.findByIdIn(List.of(id)).stream().findFirst()
			.orElseThrow(NotificationService::notFound);
		return new Entry(notification, recipient);
	}

	private List<Entry> inboxOf(UUID accountId) {
		List<NotificationRecipient> recipients = recipientRepository.findByAccountId(accountId);
		if (recipients.isEmpty()) {
			return List.of();
		}
		Map<UUID, Notification> notifications = notificationRepository.findByIdIn(recipients.stream()
			.map(NotificationRecipient::getNotificationId)
			.toList()).stream()
			.collect(Collectors.toMap(Notification::getId, Function.identity()));
		return recipients.stream()
			.filter(recipient -> notifications.containsKey(recipient.getNotificationId()))
			.map(recipient -> new Entry(notifications.get(recipient.getNotificationId()), recipient))
			.sorted(INBOX_ORDER)
			.toList();
	}

	private Map<UUID, String> clubNamesOf(List<Notification> notifications) {
		List<UUID> clubIds = notifications.stream().map(Notification::getClubId).filter(id -> id != null).distinct()
			.toList();
		return clubIds.isEmpty() ? Map.of() : clubQuery.namesOf(clubIds);
	}

	static NotificationSummaryResponse summaryOf(Entry entry, Map<UUID, String> clubNames) {
		Notification notification = entry.notification();
		return new NotificationSummaryResponse(notification.getId(), notification.getKind(),
			notification.getCategory(), notification.getTitle(), notification.getClubId(),
			notification.getClubId() == null ? null : clubNames.get(notification.getClubId()),
			notification.getCreatedAt(), entry.recipient().getReadAt(), notification.target(),
			notification.isPinned());
	}

	private static BusinessException notFound() {
		return new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);
	}

	record Entry(Notification notification, NotificationRecipient recipient) {
	}

}
