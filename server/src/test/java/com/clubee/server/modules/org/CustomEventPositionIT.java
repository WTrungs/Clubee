package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.dto.AddSubcommitteeMemberRequest;
import com.clubee.server.modules.event.service.EventSubcommitteeService;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.EventPositionRecorder;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.dto.CreatePositionRequest;
import com.clubee.server.modules.org.dto.CreateRoleRequest;
import com.clubee.server.modules.org.dto.RevokePositionRequest;
import com.clubee.server.modules.org.service.PositionService;
import com.clubee.server.modules.org.service.PositionQueryService;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.HandoverLeadTransfer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class CustomEventPositionIT {
	@Autowired PositionService positions;
	@Autowired PositionQueryService positionQueries;
	@Autowired RoleManagementService roles;
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired EventRepository events;
	@Autowired EventSubcommitteeRepository subs;
	@Autowired EventStaffRepository staff;
	@Autowired ScopedPermissionQuery permissions;
	@Autowired EventPositionRecorder recorder;
	@Autowired HandoverLeadTransfer handover;
	@Autowired EventSubcommitteeService subcommittees;
	@Autowired TransactionTemplate transactions;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;
	@MockitoSpyBean com.clubee.server.modules.org.api.AuditLog audit;

	@Test
	void eventAssignmentHasOwnDatesAndOnlyGrantsInsideItsEvent() {
		var f = fixture("EVENT");
		var assigned = positions.assign(f.club(), f.actor(), request(f, f.event(), f.today(), f.today().plusYears(2)));
		assertThat(assigned.role()).isEqualTo(PositionRole.EVENT_CUSTOM);
		assertThat(assigned.status()).isEqualTo("ACTIVE");
		assertThat(positionQueries.list(f.club(), f.actor(), f.role(), null, null, null, null, null, "CURRENT", 0, 20).content())
			.singleElement().satisfies(item -> assertThat(item.id()).isEqualTo(assigned.id()));
		assertThat(positionQueries.list(f.club(), f.person(), f.role(), null, null, null, null, null, "CURRENT", 0, 20).content())
			.singleElement().satisfies(item -> assertThat(item.id()).isEqualTo(assigned.id()));
		assertThat(jdbc.queryForObject("select term_id is null from position_assignment where id = ?", Boolean.class, assigned.id())).isTrue();
		assertThat(permissions.permissionsOf(f.club(), f.person(), "EVENT", f.event()).roleIdsByPermission()).containsKey("TASK-01");
		assertThat(permissions.permissionsOf(f.club(), f.person(), "SUBCOMMITTEE", f.sub()).roleIdsByPermission()).containsKey("TASK-01");
		assertThat(permissions.permissionsOf(f.club(), f.person(), "CLUB", f.club()).roleIdsByPermission()).doesNotContainKey("TASK-01");
		var revoked = positions.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Kết thúc phân công", f.today(), assigned.version()));
		assertThat(revoked.status()).isEqualTo("ENDED");
		assertThat(permissions.permissionsOf(f.club(), f.person(), "EVENT", f.event()).roleIdsByPermission()).doesNotContainKey("TASK-01");
		assertThatThrownBy(() -> positions.revoke(f.club(), f.actor(), assigned.id(), new RevokePositionRequest("Phiên bản đã cũ", f.today(), assigned.version())))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
	}

	@Test
	void subcommitteeAssignmentRejectsOtherScopeAndUnqualifiedRecipient() {
		var f = fixture("SUBCOMMITTEE");
		var other = subs.save(EventSubcommittee.create(f.event(), f.club(), "Hậu cần", "", null));
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, other.getId(), f.today(), f.today().plusDays(10))))
			.isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, UUID.randomUUID(), f.today(), f.today().plusDays(10))))
			.isInstanceOf(BusinessException.class);
		var assigned = positions.assign(f.club(), f.actor(), request(f, f.sub(), f.today(), f.today().plusDays(10)));
		assertThat(assigned.status()).isEqualTo("ACTIVE");
		assertThat(permissions.permissionsOf(f.club(), f.person(), "SUBCOMMITTEE", f.sub()).roleIdsByPermission()).containsKey("TASK-01");
		assertThat(permissions.permissionsOf(f.club(), f.person(), "SUBCOMMITTEE", other.getId()).roleIdsByPermission()).doesNotContainKey("TASK-01");
		assertThat(permissions.permissionsOf(f.club(), f.person(), "EVENT", f.event()).roleIdsByPermission()).doesNotContainKey("TASK-01");
	}

	@Test
	void losingLeadEligibilityEndsAssignmentPermanentlyAfterJoiningStaff() {
		var f = fixture("EVENT");
		var assigned = positions.assign(f.club(), f.actor(), new CreatePositionRequest(f.actor(), "EVENT_CUSTOM", f.role(), f.event(), f.today(), f.today().plusDays(10)));
		transactions.executeWithoutResult(status -> handover.replace(f.club(), f.event(), f.actor(), f.person(), f.actor()));
		assertThat(jdbc.queryForObject("select revoked_at is not null from position_assignment where id = ?", Boolean.class, assigned.id())).isTrue();
		subcommittees.addMember(f.club(), f.event(), f.sub(), f.actor(), new AddSubcommitteeMemberRequest(f.actor()));
		assertThat(permissions.permissionsOf(f.club(), f.actor(), "EVENT", f.event()).roleIdsByPermission().getOrDefault("TASK-01", java.util.Set.of())).doesNotContain(f.role());
	}

	@Test
	void formerLeadKeepsAssignmentWhenStillStaffAndRollbackRestoresIt() {
		var f = fixture("EVENT");
		var assigned = positions.assign(f.club(), f.actor(), new CreatePositionRequest(f.actor(), "EVENT_CUSTOM", f.role(), f.event(), f.today(), f.today().plusDays(10)));
		transactions.executeWithoutResult(status -> {
			handover.replace(f.club(), f.event(), f.actor(), f.person(), f.actor());
			status.setRollbackOnly();
		});
		assertThat(jdbc.queryForObject("select revoked_at is null from position_assignment where id = ?", Boolean.class, assigned.id())).isTrue();
		assertThat(events.findByIdAndClubId(f.event(), f.club()).orElseThrow().getLeadAccountId()).isEqualTo(f.actor());
		subcommittees.addMember(f.club(), f.event(), f.sub(), f.actor(), new AddSubcommitteeMemberRequest(f.actor()));
		transactions.executeWithoutResult(status -> handover.replace(f.club(), f.event(), f.actor(), f.person(), f.actor()));
		assertThat(jdbc.queryForObject("select revoked_at is null from position_assignment where id = ?", Boolean.class, assigned.id())).isTrue();
		assertThat(permissions.permissionsOf(f.club(), f.actor(), "EVENT", f.event()).roleIdsByPermission().get("TASK-01")).contains(f.role());
	}

	@Test
	void closingCancelsFutureAssignment() {
		var f = fixture("EVENT");
		var future = positions.assign(f.club(), f.actor(), request(f, f.event(), f.today().plusDays(2), f.today().plusDays(10)));
		var event = events.findByIdAndClubId(f.event(), f.club()).orElseThrow();
		event.close();
		events.saveAndFlush(event);
		recorder.finishEvent(f.club(), f.actor(), f.event(), "Đóng sự kiện");
		assertThat(jdbc.queryForObject("select revoked_on < start_on from position_assignment where id = ?", Boolean.class, future.id())).isTrue();
		assertThat(positionQueries.list(f.club(), f.actor(), null, null, "EVENT", f.event(), f.person(), null, "ENDED", 0, 20).content())
			.extracting(item -> item.id()).contains(future.id());
	}

	@Test
	void invalidDatesDuplicatesInactiveMemberAndPermissionCeilingAreRejected() {
		var f = fixture("EVENT");
		jdbc.update("update org_club_role set role_level = 1 where id = ?", f.role());
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, f.event(), f.today(), f.today().plusDays(1))))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.LEVEL_TOO_HIGH);
		jdbc.update("update org_club_role set role_level = 5 where id = ?", f.role());
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, f.event(), f.today(), f.today().minusDays(1)))).isInstanceOf(BusinessException.class);
		jdbc.update("update membership set status = 'ON_LEAVE' where club_id = ? and account_id = ?", f.club(), f.person());
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, f.event(), f.today(), f.today().plusDays(1)))).isInstanceOf(BusinessException.class);
		jdbc.update("update membership set status = 'PROBATION' where club_id = ? and account_id = ?", f.club(), f.person());
		var request = request(f, f.event(), f.today(), f.today().plusDays(1));
		positions.assign(f.club(), f.actor(), request);
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request)).isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.ALREADY_HOLDS);
	}

	@Test
	void checksPermissionCeilingAndRollsBackWhenAuditFails() {
		var f = fixture("EVENT");
		jdbc.update("update org_role_permission set enabled = false where role_id in (select id from org_club_role where club_id = ? and template_key is not null) and permission_code = 'TASK-01'", f.club());
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, f.event(), f.today(), f.today().plusDays(1))))
			.isInstanceOf(BusinessException.class).extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		jdbc.update("update org_role_permission set enabled = true where role_id in (select id from org_club_role where club_id = ? and template_key = 'PRESIDENT') and permission_code = 'TASK-01'", f.club());
		com.clubee.server.modules.org.api.AuditLog target = AopTestUtils.getUltimateTargetObject(audit);
		doThrow(new IllegalStateException("Audit unavailable")).when(target).record(any());
		assertThatThrownBy(() -> positions.assign(f.club(), f.actor(), request(f, f.event(), f.today(), f.today().plusDays(1))))
			.isInstanceOf(IllegalStateException.class);
		assertThat(jdbc.queryForObject("select count(*) from position_assignment where club_id = ? and account_id = ? and role = 'EVENT_CUSTOM'", Integer.class, f.club(), f.person())).isZero();
	}

	private CreatePositionRequest request(Fixture f, UUID scope, LocalDate start, LocalDate end) {
		return new CreatePositionRequest(f.person(), "EVENT_CUSTOM", f.role(), scope, start, end);
	}

	private Fixture fixture(String scope) {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID person = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		memberships.addFounder(club, actor, today);
		memberships.addFounder(club, person, today);
		var term = terms.startFirstTerm(club, today, actor);
		access.initializeRoles(club);
		access.assignFounder(club, actor, today, term.endOn());
		Instant now = Instant.now(clock);
		var event = events.saveAndFlush(Event.create(club, "CLB", "Sự kiện thử nghiệm", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, actor, actor, actor));
		var sub = subs.save(EventSubcommittee.create(event.getId(), club, "Nội dung", "", null));
		staff.save(EventStaff.join(event.getId(), sub.getId(), person, EventStaffKind.MEMBER, false, now));
		recorder.grant(club, actor, actor, PositionRole.EVENT_LEAD, event.getId(), event.getId(), club, "Phân công Trưởng BTC");
		var role = roles.create(club, actor, new CreateRoleRequest("Điều phối", "blue", 5, scope, List.of("TASK-01")));
		return new Fixture(club, actor, person, event.getId(), sub.getId(), role.id(), today);
	}

	private record Fixture(UUID club, UUID actor, UUID person, UUID event, UUID sub, UUID role, LocalDate today) {}
}
