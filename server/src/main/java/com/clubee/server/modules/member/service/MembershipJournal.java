package com.clubee.server.modules.member.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.DepartmentStint;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.entity.MembershipStatusChange;
import com.clubee.server.modules.member.repository.DepartmentStintRepository;
import com.clubee.server.modules.member.repository.MembershipStatusChangeRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MembershipJournal {

	static final String UNKNOWN_PERSON = "Người dùng không còn tồn tại";

	private final MembershipStatusChangeRepository statusChanges;

	private final DepartmentStintRepository stints;

	private final AccountDirectory accounts;

	void statusChanged(Membership membership, MemberStatus from, UUID actorId, String reason, Instant at) {
		statusChanged(membership, from, membership.getStatus(), actorId, reason, at);
	}

	void statusChanged(Membership membership, MemberStatus from, MemberStatus to, UUID actorId, String reason,
		Instant at) {
		Map<UUID, PersonName> names = namesOf(membership.getAccountId(), actorId);
		statusChanges.saveAndFlush(MembershipStatusChange.of(membership, nameIn(names, membership.getAccountId()),
			nameIn(names, actorId), from, to, reason, at));
	}

	PersonName nameOf(UUID accountId) {
		return nameIn(namesOf(accountId, accountId), accountId);
	}

	void openStint(Membership membership, MainDepartment department, LocalDate fromOn, UUID actorId, Instant at) {
		Map<UUID, PersonName> names = namesOf(membership.getAccountId(), actorId);
		stints.saveAndFlush(DepartmentStint.open(membership, nameIn(names, membership.getAccountId()), department,
			fromOn, actorId == null ? null : nameIn(names, actorId), at));
	}

	void closeStint(Membership membership, LocalDate lastDay) {
		stints.findByMembershipIdAndToOnIsNull(membership.getId()).ifPresent(stint -> {
			stint.close(lastDay);
			stints.saveAndFlush(stint);
		});
	}

	void backdateFounding(Membership membership, Instant at) {
		List<MembershipStatusChange> changes = statusChanges
			.findByMembershipIdOrderByOccurredAtDescCreatedAtDesc(membership.getId());
		if (changes.size() == 1 && changes.getFirst().getFromStatus() == null) {
			changes.getFirst().backdate(at);
			statusChanges.saveAndFlush(changes.getFirst());
		}
	}

	private Map<UUID, PersonName> namesOf(UUID personId, UUID actorId) {
		return accounts.namesOf(actorId == null || actorId.equals(personId) ? List.of(personId)
			: List.of(personId, actorId));
	}

	private static PersonName nameIn(Map<UUID, PersonName> names, UUID id) {
		return names.getOrDefault(id, new PersonName(id, UNKNOWN_PERSON));
	}

}
