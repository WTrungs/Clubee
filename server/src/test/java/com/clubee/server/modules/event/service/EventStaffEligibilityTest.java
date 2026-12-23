package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventStaffEligibilityTest {
	@Mock EventCoHostRepository invitations;
	@Mock MembershipQuery memberships;
	private final UUID host = UUID.randomUUID();
	private final UUID guest = UUID.randomUUID();
	private final UUID event = UUID.randomUUID();
	private final UUID person = UUID.randomUUID();

	@Test
	void onlyAcceptedInvitationAndWorkingMemberOfItsGuestClubCanLead() {
		var invitation = invitation();
		var staff = EventStaff.joinCoHost(event, UUID.randomUUID(), person, guest, false, Instant.now());
		when(invitations.findByEventIdAndStatus(event, EventCoHostStatus.ACCEPTED)).thenReturn(List.of(invitation));
		when(memberships.findCurrent(host, person)).thenReturn(Optional.empty());
		for (var status : new MemberStatus[] {MemberStatus.PROBATION, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE, MemberStatus.LEFT}) {
			when(memberships.findCurrent(guest, person)).thenReturn(Optional.of(
				new MembershipView(UUID.randomUUID(), guest, person, status, LocalDate.now())));
			assertThat(service().canLead(host, event, staff)).isEqualTo(MemberStatus.WORKING.contains(status));
		}
		when(memberships.findCurrent(guest, person)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), UUID.randomUUID(), person, MemberStatus.ACTIVE, LocalDate.now())));
		assertThat(service().canLead(host, event, staff)).isFalse();
		invitation.remove(person, "Kết thúc hợp tác", Instant.now());
		when(invitations.findByEventIdAndStatus(event, EventCoHostStatus.ACCEPTED)).thenReturn(List.of());
		assertThat(service().canLead(host, event, staff)).isFalse();
	}

	@Test
	void rejectsMissingInvitationAndDoesNotBorrowMembershipFromHostClub() {
		var invitation = invitation();
		var staff = EventStaff.joinCoHost(event, UUID.randomUUID(), person, guest, false, Instant.now());
		assertThat(service().canLead(host, event, staff)).isFalse();
		when(invitations.findByEventIdAndStatus(event, EventCoHostStatus.ACCEPTED)).thenReturn(List.of(invitation));
		when(memberships.findCurrent(host, person)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), host, person, MemberStatus.ACTIVE, LocalDate.now())));
		assertThat(service().canLead(host, event, staff)).isFalse();
	}

	private EventCoHost invitation() {
		var result = EventCoHost.invite(event, host, guest, "CLB khách", "", person, Instant.now());
		result.accept(person, null, Instant.now());
		return result;
	}

	private EventStaffEligibility service() {
		return new EventStaffEligibility(invitations, memberships);
	}
}
