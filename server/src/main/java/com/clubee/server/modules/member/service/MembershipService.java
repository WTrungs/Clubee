package com.clubee.server.modules.member.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.JoinedMembershipView;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.member.api.MembershipHistoryView;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MembershipService implements MembershipQuery, MembershipProvisioning {

	private static final int SEED_HOUR = 9;

	private final MembershipRepository membershipRepository;
	private final ClubMutationLock clubMutationLock;
	private final MembershipJournal journal;
	private final Clock clock;

	MembershipService(MembershipRepository membershipRepository, ClubMutationLock clubMutationLock,
		MembershipJournal journal, Clock clock) {
		this.membershipRepository = membershipRepository;
		this.clubMutationLock = clubMutationLock;
		this.journal = journal;
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<MembershipView> findCurrent(UUID clubId, UUID accountId) {
		return membershipRepository.findByClubIdAndAccountIdAndStatusNot(clubId, accountId, MemberStatus.LEFT)
			.map(MembershipService::toView);
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipHistoryView> findHistoryByAccount(UUID accountId) {
		return membershipRepository.findByAccountId(accountId).stream()
			.map(item -> new MembershipHistoryView(item.getClubId(), item.getStatus(), item.getJoinedOn(), item.getLeftOn()))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipView> findCurrentByAccount(UUID accountId) {
		return membershipRepository.findByAccountIdAndStatusNot(accountId, MemberStatus.LEFT).stream()
			.map(MembershipService::toView)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipView> findCurrentByAccountInClubs(UUID accountId, Collection<UUID> clubIds) {
		if (clubIds.isEmpty()) {
			return List.of();
		}
		return membershipRepository.findByAccountIdAndClubIdInAndStatusNot(accountId, clubIds, MemberStatus.LEFT)
			.stream()
			.map(MembershipService::toView)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipView> findWorkingByClub(UUID clubId) {
		return membershipRepository.findByClubIdAndStatusIn(clubId, MemberStatus.WORKING).stream()
			.map(MembershipService::toView)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipView> findActiveByClub(UUID clubId) {
		return membershipRepository.findByClubIdAndStatusIn(clubId, java.util.Set.of(MemberStatus.ACTIVE)).stream()
			.map(MembershipService::toView)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipView> findRosterByClub(UUID clubId) {
		return membershipRepository.findByClubIdAndStatusIn(clubId, MemberStatus.ROSTER).stream()
			.map(MembershipService::toView)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public long countRoster(UUID clubId) {
		return membershipRepository.countByClubIdAndStatusIn(clubId, MemberStatus.ROSTER);
	}

	@Override
	@Transactional(readOnly = true)
	public List<MembershipView> findByStatuses(UUID clubId, Set<MemberStatus> statuses) {
		if (statuses.isEmpty()) {
			return List.of();
		}
		return membershipRepository.findByClubIdAndStatusIn(clubId, statuses).stream()
			.map(MembershipService::toView)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasJoined(UUID clubId, UUID accountId) {
		return membershipRepository.existsByClubIdAndAccountIdAndJoinedOnIsNotNull(clubId, accountId);
	}

	@Override
	@Transactional(readOnly = true)
	public List<JoinedMembershipView> findJoinedByAccount(UUID accountId) {
		return membershipRepository.findByAccountIdAndJoinedOnIsNotNull(accountId).stream()
			.map(membership -> new JoinedMembershipView(membership.getClubId(), membership.getStatus(),
				membership.getJoinedOn(), membership.getLeftOn(), membership.getMainDepartmentId()))
			.toList();
	}

	@Override
	@Transactional
	public MembershipView addFounder(UUID clubId, UUID accountId, LocalDate joinedOn) {
		clubMutationLock.acquire(clubId);
		Membership founder = membershipRepository.saveAndFlush(Membership.founder(clubId, accountId, joinedOn));
		journal.statusChanged(founder, null, accountId, null, Instant.now(clock));
		return toView(founder);
	}

	@Override
	@Transactional
	public UUID createIfMissing(MembershipSeed seed) {
		clubMutationLock.acquire(seed.clubId());
		if (seed.status() == MemberStatus.LEFT) {
			return membershipRepository.findByAccountId(seed.accountId()).stream()
				.filter(item -> item.getClubId().equals(seed.clubId()) && item.getStatus() == MemberStatus.LEFT)
				.findFirst()
				.map(Membership::getId)
				.orElseGet(() -> create(seed));
		}
		return membershipRepository
			.findByClubIdAndAccountIdAndStatusNot(seed.clubId(), seed.accountId(), MemberStatus.LEFT)
			.map(current -> complete(current, seed))
			.orElseGet(() -> create(seed));
	}

	private UUID complete(Membership current, MembershipSeed seed) {
		boolean backdated = seed.joinedOn() != null && current.getJoinedOn() != null
			&& seed.joinedOn().isBefore(current.getJoinedOn());
		boolean assigned = seed.mainDepartment() != null && current.getMainDepartmentId() == null;
		if (backdated) {
			current.backdateJoinedOn(seed.joinedOn());
		}
		if (assigned) {
			current.assignMainDepartment(seed.mainDepartment().id());
		}
		if (backdated || assigned) {
			membershipRepository.saveAndFlush(current);
		}
		if (backdated) {
			journal.backdateFounding(current, startOf(current.getJoinedOn()));
		}
		if (assigned) {
			LocalDate fromOn = current.getJoinedOn() == null ? LocalDate.now(clock) : current.getJoinedOn();
			journal.openStint(current, seed.mainDepartment(), fromOn, seed.approverId(), startOf(fromOn));
		}
		return current.getId();
	}

	private UUID create(MembershipSeed seed) {
		Membership draft = Membership.of(seed.clubId(), seed.accountId(), seed.status(), seed.joinedOn(),
			null, seed.mainDepartment() == null ? null : seed.mainDepartment().id());
		draft.describe(seed.requestedAt(), seed.introduction(), seed.displayTitle());
		if (seed.status() == MemberStatus.LEFT) {
			draft.leave(seed.exitKind(), seed.leaveReason(), seed.leftOn());
		}
		Membership membership = membershipRepository.saveAndFlush(draft);
		recordSeedHistory(membership, seed);
		return membership.getId();
	}

	private void recordSeedHistory(Membership membership, MembershipSeed seed) {
		UUID person = membership.getAccountId();
		UUID approver = seed.approverId() == null ? person : seed.approverId();
		if (approver.equals(person) && seed.joinedOn() != null) {
			recordFounderHistory(membership, seed);
			return;
		}
		journal.statusChanged(membership, null, MemberStatus.PENDING, person, null, membership.getRequestedAt());
		if (seed.joinedOn() == null) {
			return;
		}
		Instant joinedAt = startOf(seed.joinedOn());
		if (seed.mainDepartment() != null) {
			journal.openStint(membership, seed.mainDepartment(), seed.joinedOn(), approver, joinedAt);
		}
		MemberStatus approved = seed.status() == MemberStatus.PROBATION ? MemberStatus.PROBATION : MemberStatus.ACTIVE;
		journal.statusChanged(membership, MemberStatus.PENDING, approved, approver, null, joinedAt);
		if (seed.status() == MemberStatus.ON_LEAVE && seed.onLeaveSince() != null) {
			journal.statusChanged(membership, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE, approver,
				seed.onLeaveReason(), startOf(seed.onLeaveSince()));
		}
		if (seed.status() == MemberStatus.LEFT) {
			journal.closeStint(membership, seed.leftOn());
			journal.statusChanged(membership, MemberStatus.ACTIVE, MemberStatus.LEFT,
				seed.exitKind() == MembershipExit.RESIGNED ? person : approver, seed.leaveReason(),
				startOf(seed.leftOn()));
		}
	}

	private void recordFounderHistory(Membership membership, MembershipSeed seed) {
		Instant joinedAt = startOf(seed.joinedOn());
		UUID founder = membership.getAccountId();
		journal.statusChanged(membership, null, MemberStatus.ACTIVE, founder, null, joinedAt);
		if (seed.mainDepartment() != null) {
			journal.openStint(membership, seed.mainDepartment(), seed.joinedOn(), founder, joinedAt);
		}
	}

	private static Instant startOf(LocalDate day) {
		return day.atTime(SEED_HOUR, 0).atZone(ClockConfig.ZONE).toInstant();
	}

	private static MembershipView toView(Membership membership) {
		return new MembershipView(membership.getId(), membership.getClubId(), membership.getAccountId(),
			membership.getStatus(), membership.getJoinedOn(), membership.getMainDepartmentId());
	}

}
