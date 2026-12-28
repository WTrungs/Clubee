package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.DateText;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.account.api.AccountProfileQuery;
import com.clubee.server.modules.club.api.ClubMembershipPolicyQuery;
import com.clubee.server.modules.club.api.ClubPublicInfo;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.dto.CreateInvitationRequest;
import com.clubee.server.modules.roster.dto.InvitationPreviewResponse;
import com.clubee.server.modules.roster.dto.InvitationPreviewResponse.InvitingClub;
import com.clubee.server.modules.roster.dto.InvitationPreviewResponse.LatestMembership;
import com.clubee.server.modules.roster.dto.InvitationResponse;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.dto.VersionRequest;
import com.clubee.server.modules.roster.entity.InvitationKind;
import com.clubee.server.modules.roster.entity.InvitationStatus;
import com.clubee.server.modules.roster.entity.MemberInvitation;
import com.clubee.server.modules.roster.repository.MemberInvitationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InvitationService {

	private static final int DEFAULT_SIZE = 20;

	private static final int EMAIL_MAX = 254;

	private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private static final String REVOKE = "REVOKE";

	private static final String REQUEST_TO_JOIN = "REQUEST_TO_JOIN";

	private final RosterGate gate;

	private final MemberInvitationRepository invitations;

	private final AccountProfileQuery profiles;

	private final ClubMembershipPolicyQuery clubs;

	private final MembershipQuery memberships;

	private final MembershipRecords records;

	private final RosterPeople people;

	private final InvitationMails mails;

	private final Notifier notifier;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<InvitationResponse> list(String clubId, UUID accountId, String status, int page, int size) {
		RosterViewer viewer = gate.enterExisting(clubId, accountId);
		RosterGate.require(viewer, Permission.MEM_02, "error.invitation.forbidden.view");
		Optional<InvitationStatus> wanted = InvitationStatus.parse(status);
		if (status != null && wanted.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("validation.invitation.status")
				.withFieldError("status", "validation.invitation.status");
		}
		Instant now = Instant.now(clock);
		List<MemberInvitation> rows = invitations.findByClubIdOrderByCreatedAtDescIdDesc(viewer.clubId()).stream()
			.filter(invitation -> wanted.isEmpty() || invitation.statusAt(now) == wanted.get())
			.toList();
		Map<UUID, PersonRefResponse> names = people.of(rows.stream()
			.flatMap(invitation -> Stream.of(Optional.of(invitation.getCreatedBy()),
				Optional.ofNullable(invitation.getRevokedBy())))
			.flatMap(Optional::stream)
			.toList());
		return Pages.slice(rows, page, size, DEFAULT_SIZE, invitation -> response(invitation, names, now));
	}

	@Transactional
	public InvitationResponse create(String clubId, UUID actorId, CreateInvitationRequest request) {
		RosterViewer viewer = gate.enterExistingForWrite(clubId, actorId);
		RosterGate.require(viewer, Permission.MEM_02, "error.invitation.forbidden.create");
		Instant now = Instant.now(clock);
		Instant expiresAt = now.plus(Duration.ofDays(viewer.club().inviteLinkDays()));
		if (InvitationKind.LINK.name().equals(request.kind())) {
			return response(invitations.saveAndFlush(MemberInvitation.link(viewer.clubId(), InvitationTokens.next(),
				actorId, expiresAt)), now);
		}
		if (!InvitationKind.EMAIL.name().equals(request.kind())) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("validation.invitation.kind")
				.withFieldError("kind", "validation.invitation.kind");
		}
		String email = validEmail(request.email());
		Optional<UUID> invitee = profiles.findIdByEmail(email);
		invitee.ifPresent(accountId -> requireNotMember(viewer.clubId(), accountId));
		requireNoActiveInvitation(viewer.clubId(), email, now);
		MemberInvitation invitation = invitations.saveAndFlush(MemberInvitation.email(viewer.clubId(),
			InvitationTokens.next(), email, actorId, expiresAt));
		String inviter = people.of(actorId).fullName();
		mails.send(invitation, viewer.club().name(), inviter);
		invitee.ifPresent(accountId -> notifier.notify(List.of(accountId), new Notice(viewer.clubId(),
			NotificationCategory.MEMBERSHIP, "Bạn được mời gia nhập " + viewer.club().name(),
			inviter + " mời bạn gia nhập. Lời mời còn hiệu lực đến " + DateText.dateTime(expiresAt) + ".",
			NotificationTarget.invitation(viewer.clubId(), invitation.getToken()), actorId)));
		return response(invitation, now);
	}

	@Transactional
	public InvitationResponse revoke(String clubId, UUID actorId, String invitationId, VersionRequest request) {
		RosterViewer viewer = gate.enterExistingForWrite(clubId, actorId);
		RosterGate.require(viewer, Permission.MEM_02, "error.invitation.forbidden.revoke");
		MemberInvitation invitation = QueryParams.uuid(invitationId)
			.flatMap(id -> invitations.findByIdAndClubId(id, viewer.clubId()))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND));
		RosterGate.requireVersion(request.version(), invitation.getVersion(), "error.invitation.versionConflict");
		Instant now = Instant.now(clock);
		if (invitation.statusAt(now) != InvitationStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.INVITATION_NOT_ACTIVE)
				.withDetail("error.invitation.alreadyInactive");
		}
		invitation.revoke(actorId, now);
		return response(invitations.saveAndFlush(invitation), now);
	}

	@Transactional(readOnly = true)
	public InvitationPreviewResponse preview(String token, UUID accountId) {
		MemberInvitation invitation = invitations.findByToken(token)
			.orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND)
				.withDetail("error.invitation.linkNotFound"));
		if (!isFor(invitation, accountId)) {
			throw new BusinessException(ErrorCode.INVITATION_FOR_OTHER);
		}
		Optional<MembershipView> current = memberships.findCurrent(invitation.getClubId(), accountId);
		ClubPublicInfo club = clubs
			.findPublicInfo(invitation.getClubId(), current.filter(MembershipView::canAccessClub).isPresent())
			.orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND)
				.withDetail("error.invitation.linkNotFound"));
		InvitationStatus status = invitation.statusAt(Instant.now(clock));
		return new InvitationPreviewResponse(invitation.getToken(), invitation.getKind(), status,
			new InvitingClub(club.id(), club.name(), club.shortName(), club.field(), club.description(),
				club.logoUrl(), club.coverUrl(), club.contactEmail(), club.contactPhone(), club.contactUrl(),
				club.collectsStudentId()),
			people.of(invitation.getCreatedBy()), invitation.getExpiresAt(),
			records.findByPerson(invitation.getClubId(), accountId).stream()
				.findFirst()
				.map(InvitationService::latest)
				.orElse(null),
			status == InvitationStatus.ACTIVE && current.isEmpty() ? List.of(REQUEST_TO_JOIN) : List.of());
	}

	MemberInvitation requireUsable(UUID clubId, String token, UUID accountId, Instant now) {
		MemberInvitation invitation = invitations.findByToken(token)
			.filter(candidate -> candidate.getClubId().equals(clubId))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_ACTIVE));
		if (!isFor(invitation, accountId)) {
			throw new BusinessException(ErrorCode.INVITATION_FOR_OTHER);
		}
		if (invitation.statusAt(now) != InvitationStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.INVITATION_NOT_ACTIVE);
		}
		return invitation;
	}

	void use(MemberInvitation invitation) {
		invitations.countUse(invitation.getId());
	}

	private boolean isFor(MemberInvitation invitation, UUID accountId) {
		return invitation.getKind() == InvitationKind.LINK
			|| Optional.ofNullable(profiles.profilesOf(List.of(accountId)).get(accountId))
				.filter(profile -> invitation.isFor(profile.email()))
				.isPresent();
	}

	private void requireNotMember(UUID clubId, UUID accountId) {
		memberships.findCurrent(clubId, accountId).ifPresent(current -> {
			boolean pending = current.status() == MemberStatus.PENDING;
			throw new BusinessException(ErrorCode.ALREADY_MEMBER)
				.withDetail(pending ? "error.invitation.alreadyPending" : "error.invitation.alreadyMember")
				.withFieldError("email",
					pending ? "validation.invitation.alreadyPending" : "validation.invitation.alreadyMember");
		});
	}

	private void requireNoActiveInvitation(UUID clubId, String email, Instant now) {
		if (invitations.findByClubIdAndEmail(clubId, email).stream()
			.anyMatch(invitation -> invitation.statusAt(now) == InvitationStatus.ACTIVE)) {
			throw new BusinessException(ErrorCode.INVITATION_EXISTS)
				.withFieldError("email", "validation.invitation.exists");
		}
	}

	private InvitationResponse response(MemberInvitation invitation, Instant now) {
		return response(invitation, people.of(Stream.of(Optional.of(invitation.getCreatedBy()),
			Optional.ofNullable(invitation.getRevokedBy())).flatMap(Optional::stream).toList()), now);
	}

	private static InvitationResponse response(MemberInvitation invitation, Map<UUID, PersonRefResponse> names,
		Instant now) {
		InvitationStatus status = invitation.statusAt(now);
		return new InvitationResponse(invitation.getId(), invitation.getKind(), invitation.getToken(),
			invitation.getEmail(), status, names.get(invitation.getCreatedBy()), invitation.getCreatedAt(),
			invitation.getExpiresAt(), invitation.getRevokedAt(),
			invitation.getRevokedBy() == null ? null : names.get(invitation.getRevokedBy()),
			invitation.getUseCount(), status == InvitationStatus.ACTIVE ? List.of(REVOKE) : List.of(),
			invitation.getVersion());
	}

	private static LatestMembership latest(MembershipRecord membership) {
		return new LatestMembership(membership.status(), membership.exitKind(),
			membership.exitKind() == MembershipExit.REJECTED ? membership.leaveReason() : null);
	}

	private static String validEmail(String value) {
		String email = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
		if (email.length() > EMAIL_MAX || !EMAIL.matcher(email).matches()) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.invitation.email")
				.withFieldError("email", "validation.email.invalid");
		}
		return email;
	}

}
