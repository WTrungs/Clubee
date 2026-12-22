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
		assertThat(query.findByClub(club)).extracting(item -> item.role())
			.containsExactly(PositionRole.EVENT_LEAD, PositionRole.SUBCOMMITTEE_LEAD);
		assertThat(query.findByClub(UUID.randomUUID())).isEmpty();
		event.close();
		events.save(event);
		assertThat(query.findByClub(club)).isEmpty();
	}
}
