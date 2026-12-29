package com.clubee.server.modules.member.service;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.DepartmentStintEntry;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberInfoEntry;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipStatusEntry;
import com.clubee.server.modules.member.entity.DepartmentStint;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.entity.MembershipStatusChange;
import com.clubee.server.modules.member.repository.DepartmentStintRepository;
import com.clubee.server.modules.member.repository.MembershipInfoChangeRepository;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.member.repository.MembershipStatusChangeRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipRecordsService implements MembershipRecords {

	private final MembershipRepository memberships;

	private final MembershipStatusChangeRepository statusChanges;

	private final MembershipInfoChangeRepository infoChanges;

	private final DepartmentStintRepository stints;

	@Override
	public Optional<MembershipRecord> find(UUID clubId, UUID membershipId) {
		return memberships.findByIdAndClubId(membershipId, clubId).map(MembershipRecordsService::toRecord);
	}

	@Override
	public Optional<UUID> accountOf(UUID clubId, UUID membershipId) {
		return memberships.findAccountId(clubId, membershipId);
	}

	@Override
	public List<MembershipRecord> findByClub(UUID clubId, Set<MemberStatus> statuses) {
		return statuses.isEmpty() ? List.of() : toRecords(memberships.findByClubIdAndStatusIn(clubId, statuses));
	}

	@Override
	public Map<UUID, Integer> countPendingByClub(Collection<UUID> clubIds) {
		return clubIds.isEmpty() ? Map.of() : ClubCount.byClub(memberships.countPendingByClub(clubIds));
	}

	@Override
	public List<MembershipRecord> findByPerson(UUID clubId, UUID accountId) {
		return toRecords(memberships.findByClubIdAndAccountIdInOrderByRequestedAtDesc(clubId, List.of(accountId)));
	}

	@Override
	public List<MembershipRecord> findByPeople(UUID clubId, Collection<UUID> accountIds) {
		return accountIds.isEmpty() ? List.of()
			: toRecords(memberships.findByClubIdAndAccountIdInOrderByRequestedAtDesc(clubId, accountIds));
	}

	@Override
	public List<MembershipRecord> findByAccount(UUID accountId) {
		return toRecords(memberships.findByAccountIdOrderByRequestedAtDesc(accountId));
	}

	@Override
	public List<Integer> joinYears(UUID clubId) {
		return memberships.findJoinYears(clubId);
	}

	@Override
	public List<MembershipStatusEntry> statusHistory(UUID membershipId) {
		return statusChanges.findByMembershipIdOrderByOccurredAtDescCreatedAtDesc(membershipId).stream()
			.map(MembershipRecordsService::toEntry)
			.toList();
	}

	@Override
	public List<MemberInfoEntry> infoHistory(UUID membershipId) {
		return infoChanges.findByMembershipIdOrderByOccurredAtDescCreatedAtDesc(membershipId).stream()
			.map(change -> new MemberInfoEntry(change.getOccurredAt(),
				new PersonName(change.getActorId(), change.getActorName()), change.getField(), change.getFromValue(),
				change.getToValue()))
			.toList();
	}

	@Override
	public List<DepartmentStintEntry> departmentHistory(UUID membershipId) {
		return stints.findByMembershipIdOrderByOpenedAtDescCreatedAtDesc(membershipId).stream()
			.map(MembershipRecordsService::toEntry)
			.toList();
	}

	@Override
	public List<MembershipStatusEntry> statusHistoryOfClub(UUID clubId) {
		return statusChanges.findByClubIdOrderByOccurredAtDescCreatedAtDesc(clubId).stream()
			.map(MembershipRecordsService::toEntry)
			.toList();
	}

	@Override
	public List<DepartmentStintEntry> departmentHistoryOfClub(UUID clubId) {
		return stints.findByClubIdOrderByOpenedAtDescCreatedAtDesc(clubId).stream()
			.map(MembershipRecordsService::toEntry)
			.toList();
	}

	static MembershipRecord toRecord(Membership membership) {
		return new MembershipRecord(membership.getId(), membership.getClubId(), membership.getAccountId(),
			membership.getStatus(), membership.getJoinedOn(), membership.getLeftOn(), membership.getMainDepartmentId(),
			membership.getIntroduction(), membership.getRequestedAt(), membership.getDisplayTitle(),
			membership.getInternalNote(), membership.getExitKind(), membership.getLeaveReason(),
			membership.getInvitationId(), membership.getVersion());
	}

	private static List<MembershipRecord> toRecords(List<Membership> rows) {
		return rows.stream().map(MembershipRecordsService::toRecord).toList();
	}

	private static MembershipStatusEntry toEntry(MembershipStatusChange change) {
		return new MembershipStatusEntry(change.getId(), change.getMembershipId(), change.getOccurredAt(),
			new PersonName(change.getAccountId(), change.getPersonName()),
			new PersonName(change.getActorId(), change.getActorName()), change.getFromStatus(), change.getToStatus(),
			change.getReason());
	}

	private static DepartmentStintEntry toEntry(DepartmentStint stint) {
		return new DepartmentStintEntry(stint.getId(), stint.getMembershipId(),
			new PersonName(stint.getAccountId(), stint.getPersonName()),
			new MainDepartment(stint.getDepartmentId(), stint.getDepartmentName()), stint.getFromOn(), stint.getToOn(),
			stint.getChangedBy() == null ? null : new PersonName(stint.getChangedBy(), stint.getChangedByName()),
			stint.getOpenedAt());
	}

}
