package com.clubee.server.modules.member.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface MembershipQuery {

	Optional<MembershipView> findCurrent(UUID clubId, UUID accountId);

	List<MembershipView> findCurrentByAccount(UUID accountId);

	List<MembershipHistoryView> findHistoryByAccount(UUID accountId);

	List<MembershipView> findCurrentByAccountInClubs(UUID accountId, Collection<UUID> clubIds);

	List<MembershipView> findWorkingByClub(UUID clubId);

	List<MembershipView> findActiveByClub(UUID clubId);

	List<MembershipView> findRosterByClub(UUID clubId);

	long countRoster(UUID clubId);

	List<MembershipView> findByStatuses(UUID clubId, Set<MemberStatus> statuses);

	boolean hasJoined(UUID clubId, UUID accountId);

	List<JoinedMembershipView> findJoinedByAccount(UUID accountId);

}
