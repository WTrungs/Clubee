package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.entity.CoHostStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EventStaffEligibility {
	private final EventCoHostRepository invitations;
	private final MembershipQuery memberships;

	boolean canLead(UUID hostClubId, UUID eventId, EventStaff person) {
		if (!eventId.equals(person.getEventId()) || !person.isActive()) return false;
		if (person.getKind() == EventStaffKind.COLLABORATOR) return false;
		if (person.getKind() == EventStaffKind.MEMBER) {
			var membership = memberships.findCurrent(hostClubId, person.getAccountId());
			if (membership.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN);
			return membership.filter(member -> hostClubId.equals(member.clubId())
				&& MemberStatus.WORKING.contains(member.status())).isPresent();
		}
		if (person.getCoHostId() == null) throw new BusinessException(ErrorCode.FORBIDDEN);
		var invitation = invitations.findByIdAndEventId(person.getCoHostId(), eventId)
			.orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
		if (!hostClubId.equals(invitation.getHostClubId())) throw new BusinessException(ErrorCode.FORBIDDEN);
		if (invitation.getStatus() != CoHostStatus.ACCEPTED) return false;
		if (memberships.findCurrent(hostClubId, person.getAccountId()).isPresent()) return false;
		return memberships.findCurrent(invitation.getGuestClubId(), person.getAccountId())
			.filter(member -> invitation.getGuestClubId().equals(member.clubId())
				&& MemberStatus.WORKING.contains(member.status())).isPresent();
	}
}
