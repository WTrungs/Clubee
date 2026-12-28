package com.clubee.server.modules.org.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.member.api.DepartmentStintEntry;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.member.api.MembershipStatusEntry;
import com.clubee.server.modules.org.dto.PersonnelChangeResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MembershipChangeFeed {

	private final MembershipRecords records;

	List<PersonnelChangeResponse> of(UUID clubId) {
		List<MembershipStatusEntry> statuses = records.statusHistoryOfClub(clubId);
		List<PersonnelChangeResponse> changes = new ArrayList<>(statusChanges(statuses));
		changes.addAll(transfers(records.departmentHistoryOfClub(clubId), joinTimes(statuses)));
		return changes;
	}

	private static List<PersonnelChangeResponse> statusChanges(List<MembershipStatusEntry> entries) {
		return entries.stream()
			.flatMap(entry -> kindOf(entry)
				.map(kind -> new PersonnelChangeResponse(entry.id(), entry.at(),
					LocalDate.ofInstant(entry.at(), ClockConfig.ZONE), kind, entry.person(),
					entry.from() == null || entry.from() == MemberStatus.PENDING ? null : entry.from().label(),
					entry.to().label(), entry.actor(), entry.reason()))
				.stream())
			.toList();
	}

	private static List<PersonnelChangeResponse> transfers(List<DepartmentStintEntry> newestFirst,
		Map<UUID, Instant> joinTimes) {
		List<PersonnelChangeResponse> changes = new ArrayList<>();
		Map<UUID, DepartmentStintEntry> previous = new HashMap<>();
		for (DepartmentStintEntry stint : newestFirst.reversed()) {
			DepartmentStintEntry before = previous.put(stint.membershipId(), stint);
			Instant joinedAt = joinTimes.get(stint.membershipId());
			if (before != null || joinedAt != null && joinedAt.isBefore(stint.openedAt())) {
				changes.add(new PersonnelChangeResponse(stint.id(), stint.openedAt(), stint.fromOn(), "TRANSFER",
					stint.person(), before == null ? null : before.department().name(), stint.department().name(),
					stint.changedBy(), null));
			}
		}
		return changes;
	}

	private static Map<UUID, Instant> joinTimes(List<MembershipStatusEntry> entries) {
		Map<UUID, Instant> times = new HashMap<>();
		entries.stream()
			.filter(entry -> entry.to().onRoster())
			.forEach(entry -> times.merge(entry.membershipId(), entry.at(),
				(first, second) -> first.isBefore(second) ? first : second));
		return times;
	}

	private static Optional<String> kindOf(MembershipStatusEntry entry) {
		MemberStatus from = entry.from();
		MemberStatus to = entry.to();
		if (from == null || from == MemberStatus.PENDING) {
			return to.onRoster() ? Optional.of("JOIN") : Optional.empty();
		}
		return switch (to) {
			case ACTIVE -> from == MemberStatus.PROBATION ? Optional.of("CONFIRM") : Optional.of("RETURN");
			case ON_LEAVE -> Optional.of("ON_LEAVE");
			case LEFT -> Optional.of(entry.actor().id().equals(entry.person().id()) ? "RESIGN" : "REMOVED");
			case PENDING, PROBATION -> Optional.empty();
		};
	}

}
