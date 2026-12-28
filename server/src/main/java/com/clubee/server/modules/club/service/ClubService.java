package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.ClubStatusChanged;
import com.clubee.server.modules.club.api.GeneralFundQuery;
import com.clubee.server.modules.club.dto.ClubDetailResponse;
import com.clubee.server.modules.club.dto.ClubImageUrls;
import com.clubee.server.modules.club.dto.ClubStatusChangeResponse;
import com.clubee.server.modules.club.dto.ClubTransitionRequest;
import com.clubee.server.modules.club.dto.CreateClubRequest;
import com.clubee.server.modules.club.dto.TermSummaryResponse;
import com.clubee.server.modules.club.dto.UpdateClubRequest;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.entity.ClubStatusChange;
import com.clubee.server.modules.club.entity.ClubTransitionAction;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import com.clubee.server.modules.club.repository.ClubStatusChangeRepository;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClubService {

	private final ClubRepository clubRepository;

	private final ClubSettingsRepository settingsRepository;

	private final ClubStatusChangeRepository statusChangeRepository;

	private final ClubGuard clubGuard;

	private final PersonRefs personRefs;

	private final MembershipQuery membershipQuery;

	private final MembershipProvisioning membershipProvisioning;

	private final TermApi termApi;

	private final ClubAccess clubAccess;

	private final StandingPositions standingPositions;

	private final List<ClubActionSource> actionSources;

	private final ClubEventQuery clubEvents;

	private final GeneralFundQuery generalFunds;

	private final ApplicationEventPublisher eventPublisher;

	private final Validator validator;

	private final Clock clock;

	@Transactional
	public ClubDetailResponse create(UUID accountId, CreateClubRequest request) {
		Club club = establish(accountId, request.name(), request.shortName(), request.field(), request.description());
		return detail(club, clubGuard.view(club.getId(), accountId).membership());
	}

	Club establish(UUID founderId, String name, String shortName, String field, String description) {
		return establish(founderId, name, shortName, field, description, LocalDate.now(clock));
	}

	Club establish(UUID founderId, String name, String shortName, String field, String description,
		LocalDate foundedOn) {
		LocalDate today = LocalDate.now(clock);
		LocalDate effectiveFoundedOn = foundedOn != null ? foundedOn : today;
		Club club = clubRepository.saveAndFlush(Club.found(name, shortName, field, description, effectiveFoundedOn));
		settingsRepository.saveAndFlush(ClubSettings.defaults(club.getId()));
		membershipProvisioning.addFounder(club.getId(), founderId, today);
		TermView term = termApi.startFirstTerm(club.getId(), today, founderId);
		clubAccess.initializeRoles(club.getId());
		clubAccess.assignFounder(club.getId(), founderId, term.startOn(), term.endOn());
		return club;
	}

	@Transactional(readOnly = true)
	public ClubDetailResponse get(UUID clubId, UUID accountId) {
		Club club = clubGuard.find(clubId);
		boolean member = membershipQuery.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub).isPresent();
		if (!member && clubEvents.isGuest(clubId, accountId)) {
			return guestDetail(club);
		}
		return detail(club, clubGuard.view(clubId, accountId).membership());
	}

	@Transactional
	public ClubDetailResponse update(UUID clubId, UUID accountId, UpdateClubRequest request) {
		ClubGuard.Entry entry = clubGuard.write(clubId, accountId);
		if (!clubAccess.accessOf(clubId, accountId).canCode("CLB-01")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.club.forbidden.profile");
		}
		Club club = entry.club();
		ClubGuard.requireVersion(request.version(), club.getVersion(), "error.club.version.profile");
		validate(request);
		club.updateProfile(request.name(), request.shortName(), request.field(), request.description(),
			request.contactEmail(), request.contactPhone(), request.contactUrl(), request.rules(),
			request.collectsStudentId());
		return detail(clubRepository.saveAndFlush(club), entry.membership());
	}

	@Transactional
	public ClubDetailResponse transition(UUID clubId, UUID accountId, ClubTransitionRequest request) {
		ClubGuard.Entry entry = clubGuard.write(clubId, accountId);
		if (!clubAccess.accessOf(clubId, accountId).canCode("CLB-03")) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.club.forbidden.status");
		}
		Club club = entry.club();
		ClubGuard.requireVersion(request.version(), club.getVersion(), "error.club.version.status");
		ClubStatus from = club.getStatus();
		Optional<ClubStatus> target = actionOf(request.action()).map(action -> action.targetFrom(from)
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TRANSITION)));
		if (target.filter(status -> status == ClubStatus.DISSOLVED).isPresent()) {
			requireNoUnclosedEvents(clubId);
		}
		validate(request);
		ClubStatus to = target.orElseThrow(() -> new IllegalStateException("Unknown club transition"));
		club.changeStatus(to);
		Club saved = clubRepository.saveAndFlush(club);
		statusChangeRepository.saveAndFlush(ClubStatusChange.record(clubId, from, to, request.reason(), accountId));
		eventPublisher.publishEvent(new ClubStatusChanged(clubId, saved.getName(), from.name(), to.name(),
			request.reason(), accountId));
		return detail(saved, entry.membership());
	}

	private void requireNoUnclosedEvents(UUID clubId) {
		List<String> names = clubEvents.unclosedEventNames(clubId);
		if (!names.isEmpty()) {
			throw new BusinessException(ErrorCode.CLUB_HAS_OPEN_EVENTS).withDetail("error.club.openEvents",
				Integer.toString(names.size()), String.join(", ", names));
		}
	}

	private static Optional<ClubTransitionAction> actionOf(String value) {
		return Arrays.stream(ClubTransitionAction.values())
			.filter(action -> action.name().equals(value))
			.findFirst();
	}

	private <T> void validate(T request) {
		Set<ConstraintViolation<T>> violations = validator.validate(request);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
	}

	private ClubDetailResponse detail(Club club, MembershipView membership) {
		AccessView access = clubAccess.accessOf(club.getId(), membership.accountId());
		boolean hasPreparing = termApi.hasPreparing(club.getId());
		TermView term = termApi.findCurrent(club.getId()).orElse(null);
		ClubStatusChangeResponse lastStatusChange = statusChangeRepository
			.findFirstByClubIdOrderByCreatedAtDesc(club.getId())
			.map(change -> new ClubStatusChangeResponse(change.getToStatus().name(), change.getCreatedAt(),
				personRefs.of(change.getChangedBy()), change.getReason()))
			.orElse(null);
		return new ClubDetailResponse(
			club.getId().toString(),
			club.getName(),
			club.getShortName(),
			club.getField(),
			club.getDescription(),
			club.getFoundedOn(),
			ClubImageUrls.logo(club, true),
			ClubImageUrls.cover(club, true),
			club.getContactEmail(),
			club.getContactPhone(),
			club.getContactUrl(),
			club.getRules(),
			club.isCollectsStudentId(),
			membershipQuery.countRoster(club.getId()),
			term == null ? "" : term.name(),
			term == null ? null : new TermSummaryResponse(term.id().toString(), term.name(), term.startOn(),
				term.endOn(), term.status().name()),
			access.positionTitles(),
			ClubActions.of(viewerOf(club, membership, access), term, hasPreparing, LocalDate.now(clock)),
			generalFunds.generalFundOf(club.getId()).toString(),
			"MEMBER",
			club.getStatus().name(),
			lastStatusChange,
			club.getVersion());
	}

	private static ClubDetailResponse guestDetail(Club club) {
		return new ClubDetailResponse(
			club.getId().toString(),
			club.getName(),
			club.getShortName(),
			club.getField(),
			club.getDescription(),
			club.getFoundedOn(),
			ClubImageUrls.logo(club, false),
			ClubImageUrls.cover(club, false),
			club.getContactEmail(),
			club.getContactPhone(),
			club.getContactUrl(),
			"",
			club.isCollectsStudentId(),
			0,
			"",
			null,
			List.of(),
			List.of(),
			"",
			"EVENT_GUEST",
			club.getStatus().name(),
			null,
			club.getVersion());
	}

	private ClubActions.Viewer viewerOf(Club club, MembershipView membership, AccessView access) {
		int assignLevel = standingPositions.authorityOf(club.getId(), membership.accountId(), Permission.ORG_11)
			.orElse(Integer.MAX_VALUE);
		return new ClubActions.Viewer(club.getStatus(), membership.status(), access, assignLevel, actionSources.stream()
			.flatMap(source -> source.actionsFor(club.getId(), membership.accountId()).stream())
			.toList());
	}

}
