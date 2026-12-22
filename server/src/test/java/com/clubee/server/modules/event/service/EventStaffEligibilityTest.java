package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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
		var staff = EventStaff.coHost(event, UUID.randomUUID(), person, invitation, false, Instant.now());
		when(invitations.findByIdAndEventId(invitation.getId(), event)).thenReturn(Optional.of(invitation));
		when(memberships.findCurrent(host, person)).thenReturn(Optional.empty());
		for (var status : new MemberStatus[] {MemberStatus.PROBATION, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE, MemberStatus.LEFT}) {
			when(memberships.findCurrent(guest, person)).thenReturn(Optional.of(
				new MembershipView(UUID.randomUUID(), guest, person, status, LocalDate.now())));
			assertThat(service().canLead(host, event, staff)).isEqualTo(MemberStatus.WORKING.contains(status));
		}
		when(memberships.findCurrent(guest, person)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), UUID.randomUUID(), person, MemberStatus.ACTIVE, LocalDate.now())));
		assertThat(service().canLead(host, event, staff)).isFalse();
		invitation.remove("Kết thúc hợp tác", Instant.now());
		assertThat(service().canLead(host, event, staff)).isFalse();
	}

	@Test
	void rejectsMissingSourceAndDoesNotBorrowMembershipFromHostClub() {
		var invitation = invitation();
		var staff = EventStaff.coHost(event, UUID.randomUUID(), person, invitation, false, Instant.now());
		assertThatThrownBy(() -> service().canLead(host, event, staff)).isInstanceOf(BusinessException.class);
		when(invitations.findByIdAndEventId(invitation.getId(), event)).thenReturn(Optional.of(invitation));
		when(memberships.findCurrent(host, person)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), host, person, MemberStatus.ACTIVE, LocalDate.now())));
		assertThat(service().canLead(host, event, staff)).isFalse();
	}

	private EventCoHost invitation() {
		var result = EventCoHost.invite(event, host, guest, "CLB khách", person, "", Instant.now());
		ReflectionTestUtils.setField(result, "id", UUID.randomUUID());
		result.decide(true, person, null, Instant.now());
		return result;
	}

	private EventStaffEligibility service() {
		return new EventStaffEligibility(invitations, memberships);
	}
}
