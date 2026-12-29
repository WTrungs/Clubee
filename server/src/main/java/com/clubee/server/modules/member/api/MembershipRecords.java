package com.clubee.server.modules.member.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface MembershipRecords {

	Optional<MembershipRecord> find(UUID clubId, UUID membershipId);

	Optional<UUID> accountOf(UUID clubId, UUID membershipId);

	List<MembershipRecord> findByClub(UUID clubId, Set<MemberStatus> statuses);

	Map<UUID, Integer> countPendingByClub(Collection<UUID> clubIds);

	List<MembershipRecord> findByPerson(UUID clubId, UUID accountId);

	List<MembershipRecord> findByPeople(UUID clubId, Collection<UUID> accountIds);

	List<MembershipRecord> findByAccount(UUID accountId);

	List<Integer> joinYears(UUID clubId);

	List<MembershipStatusEntry> statusHistory(UUID membershipId);

	List<MemberInfoEntry> infoHistory(UUID membershipId);

	List<DepartmentStintEntry> departmentHistory(UUID membershipId);

	List<MembershipStatusEntry> statusHistoryOfClub(UUID clubId);

	List<DepartmentStintEntry> departmentHistoryOfClub(UUID clubId);

}
