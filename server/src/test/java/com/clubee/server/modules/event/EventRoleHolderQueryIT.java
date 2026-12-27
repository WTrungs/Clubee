package com.clubee.server.modules.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfig.class)
class EventRoleHolderQueryIT {
	@Autowired EventRoleHolderQuery query;
	@Autowired EventRepository events;
	@Autowired EventSubcommitteeRepository subcommittees;
	@Autowired EventStaffRepository staff;
	@Autowired MembershipProvisioning memberships;
	@Autowired Clock clock;

	@Test
	void readsEventAndSubcommitteeLeadsFromDatabaseAndStopsWhenEventCloses() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		Instant now = Instant.now(clock);
		memberships.addFounder(club, person, LocalDate.now(clock));
		var event = events.save(Event.create(club, "CLB", "Hội thảo", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, person, person, person));
		var sub = EventSubcommittee.create(event.getId(), club, "Nội dung", "", null);
		sub.assignLead(person);
		sub = subcommittees.save(sub);
		staff.save(EventStaff.join(event.getId(), sub.getId(), person, EventStaffKind.MEMBER, false, now));
		assertThat(query.eligibleAccounts(club, "EVENT", event.getId())).containsExactly(person);
		assertThat(query.eligibleAccounts(club, "SUBCOMMITTEE", sub.getId())).containsExactly(person);
		assertThat(query.eligibleAccounts(UUID.randomUUID(), "EVENT", event.getId())).isEmpty();
		assertThat(query.findByClub(club)).extracting(item -> item.role())
			.containsExactly(PositionRole.EVENT_LEAD, PositionRole.SUBCOMMITTEE_LEAD);
		assertThat(query.findByClub(UUID.randomUUID())).isEmpty();
		event.close();
		events.save(event);
		assertThat(query.findByClub(club)).isEmpty();
		assertThat(query.eligibleAccounts(club, "EVENT", event.getId())).isEmpty();
	}

	@Test
	void customRoleCandidatesRequireHostMembershipAndMatchingStaffScopeExceptForEventLead() {
		UUID club = UUID.randomUUID();
		UUID lead = UUID.randomUUID();
		UUID member = UUID.randomUUID();
		UUID outsider = UUID.randomUUID();
		Instant now = Instant.now(clock);
		memberships.addFounder(club, lead, LocalDate.now(clock));
		memberships.addFounder(club, member, LocalDate.now(clock));
		var event = events.save(Event.create(club, "CLB", "Hội thảo", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, lead, lead, lead));
		var first = subcommittees.save(EventSubcommittee.create(event.getId(), club, "Nội dung", "", null));
		var second = subcommittees.save(EventSubcommittee.create(event.getId(), club, "Hậu cần", "", null));
		assertThat(query.eligibleAccounts(club, "EVENT", event.getId())).containsExactly(lead);
		staff.save(EventStaff.join(event.getId(), first.getId(), member, EventStaffKind.MEMBER, false, now));
		staff.save(EventStaff.join(event.getId(), first.getId(), outsider, EventStaffKind.COLLABORATOR, false, now));
		assertThat(query.eligibleAccounts(club, "EVENT", event.getId())).containsExactlyInAnyOrder(lead, member);
		assertThat(query.eligibleAccounts(club, "SUBCOMMITTEE", first.getId())).containsExactly(member);
		assertThat(query.eligibleAccounts(club, "SUBCOMMITTEE", second.getId())).isEmpty();
	}
}
