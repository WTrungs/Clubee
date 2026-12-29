package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class ScopedPermissionIT {
	@Autowired ScopedPermissionQuery query;
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired ClubRoleRepository roles;
	@Autowired ClubRolePermissionRepository permissions;
	@Autowired PositionAssignmentRepository positions;
	@Autowired DepartmentRepository departments;
	@Autowired EventRepository events;
	@Autowired EventSubcommitteeRepository subs;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;

	@Test
	void customDepartmentRoleOnlyGrantsInsideItsDepartmentAndRespectsScheduledRevocation() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, person);
		var department = departments.saveAndFlush(Department.create(club, term.id(), "Ban học tập", ""));
		var other = departments.saveAndFlush(Department.create(club, term.id(), "Ban nội dung", ""));
		var role = roles.saveAndFlush(ClubRole.custom(club, "Điều phối", 4, ScopeType.DEPARTMENT, "blue", person));
		permissions.save(ClubRolePermission.of(role.getId(), "TASK-01"));
		var position = PositionAssignment.customStanding(club, person, role, ScopeType.DEPARTMENT,
			department.getId(), today, term.endOn(), person, term.id());
		position.revoke(today.plusDays(1), Instant.now(clock), "Bàn giao ngày mai");
		positions.saveAndFlush(position);
		assertThat(query.permissionsOf(club, person, "DEPARTMENT", department.getId()).roleIdsByPermission()).containsKey("TASK-01");
		assertThat(query.permissionsOf(club, person, "CLUB", club).roleIdsByPermission()).isEmpty();
		assertThat(query.permissionsOf(club, person, "DEPARTMENT", other.getId()).roleIdsByPermission()).isEmpty();
		assertThat(query.permissionsOf(UUID.randomUUID(), person, "DEPARTMENT", department.getId()).roleIdsByPermission()).isEmpty();
		jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", club, person);
		assertThat(query.permissionsOf(club, person, "DEPARTMENT", department.getId()).roleIdsByPermission()).isEmpty();
	}

	@Test
	void eventRoleInheritsIntoItsSubcommitteesButNeverIntoAnotherEventOrClub() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		memberships.addFounder(club, person, LocalDate.now(clock));
		access.initializeRoles(club);
		Instant now = Instant.now(clock);
		var event = events.saveAndFlush(Event.create(club, "CLB", "Hội thảo", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, person, person, person));
		var other = events.saveAndFlush(Event.create(club, "CLB", "Khác", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, person, person, UUID.randomUUID()));
		var sub = subs.save(EventSubcommittee.create(event.getId(), club, "Nội dung", "", null));
		assertThat(query.permissionsOf(club, person, "EVENT", event.getId()).roleIdsByPermission()).containsKey("TASK-01").doesNotContainKey("FIN-04");
		assertThat(query.permissionsOf(club, person, "SUBCOMMITTEE", sub.getId()).roleIdsByPermission()).containsKey("TASK-01");
		assertThat(query.permissionsOf(club, person, "EVENT", other.getId()).roleIdsByPermission()).isEmpty();
		assertThat(query.permissionsOf(club, person, "CLUB", club).roleIdsByPermission()).isEmpty();
		var eventRole = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(club, PositionRole.EVENT_LEAD).orElseThrow();
		eventRole.archive(now);
		roles.saveAndFlush(eventRole);
		assertThat(query.permissionsOf(club, person, "EVENT", event.getId()).roleIdsByPermission()).isEmpty();
	}

	@Test
	void customClubRoleChangesActualAccessWithoutAStandardBoardTitle() {
		UUID club = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, person);
		var role = roles.saveAndFlush(ClubRole.custom(club, "Quản lý hồ sơ", 3, ScopeType.CLUB, "blue", person));
		permissions.save(ClubRolePermission.of(role.getId(), "CLB-01"));
		positions.saveAndFlush(PositionAssignment.customStanding(club, person, role, ScopeType.CLUB, club, today, term.endOn(), person, term.id()));
		assertThat(access.accessOf(club, person).canCode("CLB-01")).isTrue();
		assertThat(access.accessOf(club, person).canCode("CLB-02")).isFalse();
		assertThat(access.accessOf(club, person).isBoardMember()).isFalse();
		Instant now = Instant.now(clock);
		var closed = Event.create(club, "CLB", "Sự kiện đã đóng", "", now.minusSeconds(7200), now.minusSeconds(3600),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.CLOSED, person, person, person);
		closed = events.saveAndFlush(closed);
		assertThat(query.permissionsOf(club, person, "EVENT", closed.getId()).roleIdsByPermission()).containsKey("CLB-01");
		jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", club, person);
		assertThat(access.accessOf(club, person).canCode("CLB-01")).isFalse();
	}
}
