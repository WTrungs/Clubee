package com.clubee.server.modules.member.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.JoinedMembershipView;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.member.api.MembershipHistoryView;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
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

	private final MembershipRepository membershipRepository;
	private final ClubMutationLock clubMutationLock;

	MembershipService(MembershipRepository membershipRepository, ClubMutationLock clubMutationLock) {
		this.membershipRepository = membershipRepository;
		this.clubMutationLock = clubMutationLock;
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
				membership.getJoinedOn(), membership.getLeftOn()))
			.toList();
	}

	@Override
	@Transactional
	public MembershipView addFounder(UUID clubId, UUID accountId, LocalDate joinedOn) {
		clubMutationLock.acquire(clubId);
		return toView(membershipRepository.saveAndFlush(Membership.founder(clubId, accountId, joinedOn)));
	}

	@Override
	@Transactional
	public UUID createIfMissing(UUID clubId, UUID accountId, MemberStatus status, LocalDate joinedOn, LocalDate leftOn,
		UUID mainDepartmentId) {
		clubMutationLock.acquire(clubId);
		if (status == MemberStatus.LEFT) {
			Optional<Membership> existingLeft = membershipRepository.findByAccountId(accountId).stream()
				.filter(item -> item.getClubId().equals(clubId) && item.getStatus() == MemberStatus.LEFT)
				.findFirst();
			if (existingLeft.isPresent()) {
				return existingLeft.get().getId();
			}
			return membershipRepository
				.saveAndFlush(Membership.of(clubId, accountId, MemberStatus.LEFT, joinedOn, leftOn, mainDepartmentId))
				.getId();
		}
		Optional<Membership> existing = membershipRepository.findByClubIdAndAccountIdAndStatusNot(clubId, accountId,
			MemberStatus.LEFT);
		if (existing.isPresent()) {
			Membership current = existing.get();
			boolean changed = false;
			if (mainDepartmentId != null && current.getMainDepartmentId() == null) {
				current.assignMainDepartment(mainDepartmentId);
				changed = true;
			}
			if (joinedOn != null && current.getJoinedOn() != null && joinedOn.isBefore(current.getJoinedOn())) {
				current.backdateJoinedOn(joinedOn);
				changed = true;
			}
			if (changed) {
				membershipRepository.saveAndFlush(current);
			}
			return current.getId();
		}
		return membershipRepository
			.saveAndFlush(Membership.of(clubId, accountId, status, joinedOn, null, mainDepartmentId))
			.getId();
	}

	private static MembershipView toView(Membership membership) {
		return new MembershipView(membership.getId(), membership.getClubId(), membership.getAccountId(),
			membership.getStatus(), membership.getJoinedOn(), membership.getMainDepartmentId());
	}

}
