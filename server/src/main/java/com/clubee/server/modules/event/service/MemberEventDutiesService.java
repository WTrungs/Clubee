package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberEventDutiesService implements MemberEventDuties {

	private final EventStaffRepository staff;

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> coHostSubcommitteesOf(UUID accountId) {
		return staff.findByAccountIdAndKind(accountId, EventStaffKind.CO_HOST).stream()
			.map(EventStaff::getSubcommitteeId)
			.collect(Collectors.toSet());
	}

}
