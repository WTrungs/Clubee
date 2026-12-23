package com.clubee.server.modules.notification.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import com.clubee.server.modules.notification.api.AudienceGroup;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.dto.AnnouncementAudienceResponse;
import com.clubee.server.modules.notification.dto.AnnouncementReceiptResponse;
import com.clubee.server.modules.notification.dto.PersonRefResponse;
import com.clubee.server.modules.notification.dto.PinAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementResponse;
import com.clubee.server.modules.notification.dto.SentAnnouncementResponse;
import com.clubee.server.modules.notification.entity.Notification;
import com.clubee.server.modules.notification.entity.NotificationKind;
import com.clubee.server.modules.notification.entity.NotificationRecipient;
import com.clubee.server.modules.notification.repository.NotificationRecipientRepository;
import com.clubee.server.modules.notification.repository.NotificationRepository;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnnouncementService {

	static final int TITLE_MIN = 3;

	static final int TITLE_MAX = 150;

	static final int BODY_MAX = 2000;

	static final int SENT_PAGE_SIZE = 20;

	static final int RECEIPT_PAGE_SIZE = 50;

	private final ClubQuery clubQuery;

	private final MembershipQuery membershipQuery;

	private final List<AnnouncementAudienceSource> sources;

	private final NotifierService notifier;

	private final NotificationRepository notificationRepository;

	private final NotificationRecipientRepository recipientRepository;

	private final AccountDirectory accountDirectory;

	private final Clock clock;

	AnnouncementService(ClubQuery clubQuery, MembershipQuery membershipQuery, List<AnnouncementAudienceSource> sources,
		NotifierService notifier, NotificationRepository notificationRepository,
		NotificationRecipientRepository recipientRepository, AccountDirectory accountDirectory, Clock clock) {
		this.clubQuery = clubQuery;
		this.membershipQuery = membershipQuery;
		this.sources = sources.stream().sorted(Comparator.comparing(AnnouncementAudienceSource::kind)).toList();
		this.notifier = notifier;
		this.notificationRepository = notificationRepository;
		this.recipientRepository = recipientRepository;
		this.accountDirectory = accountDirectory;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<AnnouncementAudienceResponse> audiences(UUID clubId, UUID accountId) {
		requireMember(clubId, accountId);
		return groupsOf(clubId, accountId).stream()
			.map(group -> new AnnouncementAudienceResponse(group.kind(), group.scopeId(), group.label(),
				group.recipients().stream().filter(id -> !id.equals(accountId)).count()))
			.toList();
	}

	@Transactional
	public SendAnnouncementResponse send(UUID clubId, UUID accountId, SendAnnouncementRequest request) {
		requireMember(clubId, accountId);
		SendAnnouncementRequest.Audience audience = request.audience();
		Optional<AnnouncementAudienceKind> kind = Optional.ofNullable(audience)
			.flatMap(value -> Arrays.stream(AnnouncementAudienceKind.values())
				.filter(candidate -> candidate.name().equals(value.kind()))
				.findFirst());
		if (kind.isEmpty() || !(audience.scopeId() instanceof String scope)) {
			throw invalid("validation.announcement.audience").withFieldError("audience",
				"validation.announcement.audience");
		}
		Optional<UUID> scopeId = QueryParams.uuid(scope);
		AudienceGroup group = groupsOf(clubId, accountId).stream()
			.filter(candidate -> candidate.kind() == kind.get() && scopeId.filter(candidate.scopeId()::equals)
				.isPresent())
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.announcement.outOfScope"));
		String title = request.title() == null ? "" : request.title().strip();
		String body = request.body() == null ? "" : request.body().strip();
		int titleLength = title.codePointCount(0, title.length());
		int bodyLength = body.codePointCount(0, body.length());
		boolean badTitle = titleLength < TITLE_MIN || titleLength > TITLE_MAX;
		boolean badBody = bodyLength < 1 || bodyLength > BODY_MAX;
		if (badTitle || badBody) {
			BusinessException error = invalid("validation.announcement.invalid");
			if (badTitle) {
				error.withFieldError("title", "validation.announcement.title");
			}
			if (badBody) {
				error.withFieldError("body", "validation.announcement.body");
			}
			throw error;
		}
		NotificationTarget target = group.kind() == AnnouncementAudienceKind.EVENT_STAFF
			? NotificationTarget.event(clubId, group.scopeId()) : NotificationTarget.club(clubId);
		Notice notice = new Notice(clubId, NotificationCategory.ANNOUNCEMENT, title, body, target, accountId);
		Delivery delivery = notifier.deliver(group.recipients(), accountId, Notification.manual(notice,
			Boolean.TRUE.equals(request.sendEmail()), group.kind(), group.scopeId(), group.label()))
			.orElseThrow(() -> new BusinessException(ErrorCode.NO_RECIPIENTS));
		return new SendAnnouncementResponse(delivery.notification().getId(), delivery.recipientCount());
	}

	@Transactional(readOnly = true)
	public PageResponse<SentAnnouncementResponse> sent(UUID accountId, int page, int size) {
		List<UUID> clubIds = membershipQuery.findCurrentByAccount(accountId).stream()
			.filter(MembershipView::canAccessClub)
			.map(MembershipView::clubId)
			.distinct()
			.toList();
		if (clubIds.isEmpty()) {
			return Pages.slice(List.<SentAnnouncementResponse>of(), page, size, SENT_PAGE_SIZE, Function.identity());
		}
		List<Notification> notifications = notificationRepository
			.findBySenderIdAndKindAndClubIdInOrderByCreatedAtDescIdDesc(accountId, NotificationKind.MANUAL, clubIds);
		Map<UUID, List<NotificationRecipient>> recipients = notifications.isEmpty() ? Map.of()
			: recipientRepository.findByNotificationIdIn(notifications.stream().map(Notification::getId).toList())
				.stream()
				.collect(Collectors.groupingBy(NotificationRecipient::getNotificationId));
		Map<UUID, String> clubNames = clubQuery.namesOf(clubIds);
		return Pages.slice(notifications, page, size, SENT_PAGE_SIZE,
			notification -> toSent(notification, recipients.getOrDefault(notification.getId(), List.of()), clubNames));
	}

	@Transactional(readOnly = true)
	public PageResponse<AnnouncementReceiptResponse> receipts(UUID clubId, String announcementId, UUID accountId,
		String read, int page, int size) {
		Notification notification = ownAnnouncement(clubId, announcementId, accountId);
		List<NotificationRecipient> recipients = recipientRepository.findByNotificationId(notification.getId()).stream()
			.filter(recipient -> read == null || "true".equals(read) == (recipient.getReadAt() != null))
			.toList();
		Map<UUID, PersonName> names = accountDirectory.namesOf(recipients.stream()
			.map(NotificationRecipient::getAccountId)
			.toList());
		Collator collator = Collator.getInstance(Locale.of("vi"));
		List<AnnouncementReceiptResponse> rows = recipients.stream()
			.map(recipient -> new AnnouncementReceiptResponse(new PersonRefResponse(recipient.getAccountId(),
				Optional.ofNullable(names.get(recipient.getAccountId())).map(PersonName::fullName).orElse("")),
				recipient.getReadAt()))
			.sorted(Comparator.comparing(AnnouncementReceiptResponse::readAt,
				Comparator.nullsLast(Comparator.<Instant>reverseOrder()))
				.thenComparing(row -> row.person().fullName(), collator)
				.thenComparing(row -> row.person().id()))
			.toList();
		return Pages.slice(rows, page, size, RECEIPT_PAGE_SIZE, Function.identity());
	}

	@Transactional
	public SentAnnouncementResponse pin(UUID clubId, String announcementId, UUID accountId,
		PinAnnouncementRequest request) {
		Notification notification = ownAnnouncement(clubId, announcementId, accountId);
		if (request == null || !(request.pinned() instanceof Boolean pinned)) {
			throw invalid("validation.announcement.pinned").withFieldError("pinned", "validation.announcement.pinned");
		}
		if (pinned) {
			notification.pin(accountId, Instant.now(clock));
		}
		else {
			notification.unpin();
		}
		Notification saved = notificationRepository.saveAndFlush(notification);
		return toSent(saved, recipientRepository.findByNotificationId(saved.getId()),
			clubQuery.namesOf(List.of(clubId)));
	}

	private static BusinessException invalid(String detailKey) {
		return new BusinessException(ErrorCode.VALIDATION).withDetail(detailKey);
	}

	private List<AudienceGroup> groupsOf(UUID clubId, UUID accountId) {
		return sources.stream().flatMap(source -> source.groupsFor(clubId, accountId).stream()).toList();
	}

	private void requireMember(UUID clubId, UUID accountId) {
		clubQuery.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	private Notification ownAnnouncement(UUID clubId, String announcementId, UUID accountId) {
		Notification notification = QueryParams.uuid(announcementId)
			.flatMap(id -> notificationRepository.findByIdAndClubIdAndKind(id, clubId, NotificationKind.MANUAL))
			.orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
		boolean member = membershipQuery.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub)
			.isPresent();
		if (!accountId.equals(notification.getSenderId()) || !member) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.announcement.senderOnly");
		}
		return notification;
	}

	private static SentAnnouncementResponse toSent(Notification notification, List<NotificationRecipient> recipients,
		Map<UUID, String> clubNames) {
		return new SentAnnouncementResponse(notification.getId(), notification.getClubId(),
			clubNames.getOrDefault(notification.getClubId(), ""), notification.getTitle(),
			notification.getAudienceLabel() == null ? ClubAudienceSource.LABEL : notification.getAudienceLabel(),
			notification.getCreatedAt(), recipients.size(),
			recipients.stream().filter(recipient -> recipient.getReadAt() != null).count(), notification.isPinned(),
			List.of(notification.isPinned() ? "UNPIN" : "PIN"));
	}

}
