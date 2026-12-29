package com.clubee.server.modules.event.service;

import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.api.EventStaffRole;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EventRolePoints {

	private final EventStaffRepository staffRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final ContributionLedger ledger;

	void closed(Event event, Instant at) {
		List<EventStaffRole> roles = new ArrayList<>();
		if (event.getLeadAccountId() != null) {
			roles.add(new EventStaffRole(event.getLeadAccountId(), EventRole.EVENT_LEAD));
		}
		for (EventSubcommittee subcommittee : subcommitteeRepository
			.findByEventIdOrderByCreatedAtAscIdAsc(event.getId())) {
			if (subcommittee.getLeadAccountId() != null) {
				roles.add(new EventStaffRole(subcommittee.getLeadAccountId(), EventRole.SUBCOMMITTEE_LEAD));
			}
		}
		for (EventStaff staff : staffRepository.findByEventIdAndLeftAtIsNull(event.getId())) {
			if (staff.getKind() != EventStaffKind.CO_HOST) {
				roles.add(new EventStaffRole(staff.getAccountId(),
					staff.getKind() == EventStaffKind.MEMBER ? EventRole.MEMBER : EventRole.COLLABORATOR));
			}
		}
		ledger.recordEventRoles(
			new ActivityRef(event.getClubId(), ContributionRefType.EVENT, event.getId(), event.getName()), roles, at);
	}

}
