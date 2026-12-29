package com.clubee.server.modules.roster.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RosterProvisioningServiceTest {

	@Mock private MembershipQuery memberships;
	@Mock private LeaveRequestRepository requests;
	@Mock private ClubMutationLock locks;

	@Test
	void keepsExistingLeaveRequest() {
		UUID club = UUID.randomUUID();
		UUID account = UUID.randomUUID();
		UUID membership = UUID.randomUUID();
		when(memberships.findCurrent(club, account)).thenReturn(Optional.of(
			new MembershipView(membership, club, account, MemberStatus.ACTIVE, null)));
		when(requests.findFirstByMembershipIdOrderByCreatedAtDescIdDesc(membership))
			.thenReturn(Optional.of(LeaveRequest.of(club, membership, account, "Lý do hiện có")));
		new RosterProvisioningService(memberships, requests, locks).createLeaveRequestIfMissing(club, account, "Lý do mẫu");
		verify(requests, never()).saveAndFlush(any());
	}
}
