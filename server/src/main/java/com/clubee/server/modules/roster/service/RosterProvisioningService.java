package com.clubee.server.modules.roster.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.roster.api.RosterProvisioning;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("dev")
public class RosterProvisioningService implements RosterProvisioning {

	private final MembershipQuery memberships;
	private final LeaveRequestRepository requests;
	private final ClubMutationLock locks;

	public RosterProvisioningService(MembershipQuery memberships, LeaveRequestRepository requests, ClubMutationLock locks) {
		this.memberships = memberships;
		this.requests = requests;
		this.locks = locks;
	}

	@Override
	@Transactional
	public void createLeaveRequestIfMissing(UUID clubId, UUID accountId, String reason) {
		locks.acquire(clubId);
		memberships.findCurrent(clubId, accountId)
			.filter(membership -> membership.status() == MemberStatus.ACTIVE)
			.filter(membership -> requests.findFirstByMembershipIdOrderByCreatedAtDescIdDesc(membership.id()).isEmpty())
			.ifPresent(membership -> requests.saveAndFlush(LeaveRequest.of(clubId, membership.id(), accountId, reason)));
	}
}
