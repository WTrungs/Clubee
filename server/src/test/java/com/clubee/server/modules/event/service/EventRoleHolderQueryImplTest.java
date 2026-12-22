package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EventRoleHolderQueryImplTest {
	@Mock EventRepository events;
	@Mock EventSubcommitteeRepository subcommittees;
	@Mock EventStaffRepository staff;
	@Mock MembershipQuery memberships;
	@Mock EventCoHostRepository invitations;
	private final UUID club = UUID.randomUUID();
	private final UUID person = UUID.randomUUID();
	private final Instant now = Instant.parse("2026-06-01T05:00:00Z");

	@Test
	void excludesInactiveEventStatuses() {
		for (var status : List.of(EventStatus.DRAFT, EventStatus.PENDING_APPROVAL, EventStatus.CLOSED, EventStatus.CANCELLED)) {
			when(events.findByClubIdOrderByStartAtDescIdDesc(club)).thenReturn(List.of(event(status)));
			assertThat(service().findByClub(club)).isEmpty();
		}
	}

	@Test
	void includesWorkingLeadsAndExcludesCollaboratorsAndMembersOnLeave() {
		var event = event(EventStatus.APPROVED);
		var sub = EventSubcommittee.create(event.getId(), club, "Nội dung", "", null);
		ReflectionTestUtils.setField(sub, "id", UUID.randomUUID());
		sub.assignLead(person);
		when(events.findByClubIdOrderByStartAtDescIdDesc(club)).thenReturn(List.of(event));
		when(subcommittees.findByEventIdInOrderByCreatedAtAscIdAsc(any())).thenReturn(List.of(sub));
		when(memberships.findWorkingByClub(club)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), club, person, MemberStatus.PROBATION, LocalDate.of(2026, 1, 1))));
		when(staff.findByEventIdInAndLeftAtIsNull(any())).thenReturn(List.of(
			EventStaff.join(event.getId(), sub.getId(), person, EventStaffKind.MEMBER, false, now)));
		when(memberships.findCurrent(club, person)).thenReturn(java.util.Optional.of(
			new MembershipView(UUID.randomUUID(), club, person, MemberStatus.PROBATION, LocalDate.of(2026, 1, 1))));
		assertThat(service().findByClub(club)).extracting(item -> item.role())
			.containsExactly(PositionRole.EVENT_LEAD, PositionRole.SUBCOMMITTEE_LEAD);
		when(staff.findByEventIdInAndLeftAtIsNull(any())).thenReturn(List.of(
			EventStaff.join(event.getId(), sub.getId(), person, EventStaffKind.COLLABORATOR, false, now)));
		assertThat(service().findByClub(club)).extracting(item -> item.role()).containsExactly(PositionRole.EVENT_LEAD);
		when(memberships.findWorkingByClub(club)).thenReturn(List.of());
		when(staff.findByEventIdInAndLeftAtIsNull(any())).thenReturn(List.of(
			EventStaff.join(event.getId(), sub.getId(), person, EventStaffKind.MEMBER, false, now)));
		when(memberships.findCurrent(club, person)).thenReturn(java.util.Optional.of(
			new MembershipView(UUID.randomUUID(), club, person, MemberStatus.ON_LEAVE, LocalDate.of(2026, 1, 1))));
		assertThat(service().findByClub(club)).isEmpty();
	}

	@Test
	void blocksUnresolvedExternalSubcommitteeLeadInsteadOfUndercounting() {
		var event = event(EventStatus.APPROVED);
		var sub = EventSubcommittee.create(event.getId(), club, "Nội dung", "", null);
		ReflectionTestUtils.setField(sub, "id", UUID.randomUUID());
		sub.assignLead(person);
		when(events.findByClubIdOrderByStartAtDescIdDesc(club)).thenReturn(List.of(event));
		when(subcommittees.findByEventIdInOrderByCreatedAtAscIdAsc(any())).thenReturn(List.of(sub));
		when(staff.findByEventIdInAndLeftAtIsNull(any())).thenReturn(List.of(
			EventStaff.join(event.getId(), sub.getId(), person, EventStaffKind.MEMBER, false, now)));
		assertThatThrownBy(() -> service().findByClub(club))
			.isInstanceOf(BusinessException.class);
	}

	private Event event(EventStatus status) {
		var event = Event.create(club, "CLB", "Sự kiện", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, status, person, person, person);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		return event;
	}

	private EventRoleHolderQueryImpl service() {
		return new EventRoleHolderQueryImpl(events, subcommittees, staff, memberships, Clock.fixed(now, ZoneOffset.UTC),
			new EventStaffEligibility(invitations, memberships));
	}
}
