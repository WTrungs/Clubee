package com.clubee.server.modules.member.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MembershipQuery {

	Optional<MembershipView> findCurrent(UUID clubId, UUID accountId);

	List<MembershipView> findCurrentByAccount(UUID accountId);

	List<MembershipHistoryView> findHistoryByAccount(UUID accountId);

	List<MembershipView> findCurrentByAccountInClubs(UUID accountId, Collection<UUID> clubIds);

	List<MembershipView> findWorkingByClub(UUID clubId);

	List<MembershipView> findActiveByClub(UUID clubId);

	long countRoster(UUID clubId);

}
