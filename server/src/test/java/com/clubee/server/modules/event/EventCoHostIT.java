package com.clubee.server.modules.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.event.dto.AddSubcommitteeMemberRequest;
import com.clubee.server.modules.event.dto.CoHostDecisionRequest;
import com.clubee.server.modules.event.dto.InviteCoHostRequest;
import com.clubee.server.modules.event.dto.RemoveCoHostRequest;
import com.clubee.server.modules.event.dto.SetSubcommitteeLeadRequest;
import com.clubee.server.modules.event.entity.CoHostStatus;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.service.EventCoHostService;
import com.clubee.server.modules.event.service.EventSubcommitteeService;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.report.api.AuditLog;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
@Import(TestcontainersConfig.class)
class EventCoHostIT {
	@Autowired ClubRepository clubs;
	@Autowired MembershipProvisioning memberships;
	@Autowired ClubAccess access;
	@Autowired TermApi terms;
	@Autowired EventRepository events;
	@Autowired EventSubcommitteeRepository subs;
	@Autowired EventStaffRepository staff;
	@Autowired EventCoHostService service;
	@Autowired EventSubcommitteeService subService;
	@Autowired EventRoleHolderQuery holders;
	@Autowired JdbcTemplate jdbc;
	@Autowired Clock clock;
	@MockitoSpyBean AuditLog audit;

	@Test
	void acceptedCoHostStaffCanLeadAndRemovalEndsAllTheirPositionsWithoutDeletingHistory() {
		var f = fixture();
		var invited = service.invite(f.host(), f.event().getId(), f.hostActor(), new InviteCoHostRequest(f.guest(), "Hợp tác"));
		assertThatThrownBy(() -> service.invite(f.host(), f.event().getId(), f.hostActor(),
			new InviteCoHostRequest(f.guest(), "Lặp"))).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> subService.addMember(f.host(), f.event().getId(), f.sub().getId(), f.hostActor(),
			new AddSubcommitteeMemberRequest(f.guestActor(), invited.id()))).isInstanceOf(BusinessException.class);
		var accepted = service.decide(f.guest(), invited.id(), f.guestActor(), new CoHostDecisionRequest("ACCEPT", null, invited.version()));
		assertThat(accepted.status()).isEqualTo(CoHostStatus.ACCEPTED);
		assertThatThrownBy(() -> service.decide(f.guest(), invited.id(), f.guestActor(),
			new CoHostDecisionRequest("ACCEPT", null, invited.version()))).isInstanceOf(BusinessException.class);
		subService.addMember(f.host(), f.event().getId(), f.sub().getId(), f.hostActor(),
			new AddSubcommitteeMemberRequest(f.guestActor(), invited.id()));
		subService.setLead(f.host(), f.event().getId(), f.sub().getId(), f.hostActor(),
			new SetSubcommitteeLeadRequest(f.guestActor(), ""));
		assertThat(holders.findByClub(f.host())).anySatisfy(holder -> {
			assertThat(holder.role()).isEqualTo(PositionRole.SUBCOMMITTEE_LEAD);
			assertThat(holder.accountId()).isEqualTo(f.guestActor());
		});
		var removed = service.remove(f.host(), f.event().getId(), invited.id(), f.hostActor(),
			new RemoveCoHostRequest("Kết thúc hợp tác", accepted.version()));
		assertThat(removed.status()).isEqualTo(CoHostStatus.REMOVED);
		assertThat(removed.staffCount()).isZero();
		assertThat(staff.findByEventIdAndLeftAtIsNull(f.event().getId())).isEmpty();
		assertThat(subs.findByIdAndEventId(f.sub().getId(), f.event().getId()).orElseThrow().getLeadAccountId()).isNull();
		assertThat(jdbc.queryForObject("select count(*) from event_staff where event_id = ? and left_at is not null", Integer.class, f.event().getId())).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from business_audit_log where club_id = ? and action = 'REVOKE_SUBCOMMITTEE_LEAD'", Integer.class, f.host())).isEqualTo(1);
	}

	@Test
	void decisionIsRestrictedToInvitedClubAndDeclinedInvitationCanBeReplaced() {
		var f = fixture();
		var invitation = service.invite(f.host(), f.event().getId(), f.hostActor(), new InviteCoHostRequest(f.guest(), ""));
		assertThatThrownBy(() -> service.decide(f.host(), invitation.id(), f.hostActor(),
			new CoHostDecisionRequest("ACCEPT", null, invitation.version()))).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> service.decide(f.guest(), invitation.id(), f.guestActor(),
			new CoHostDecisionRequest("DECLINE", "ngắn", invitation.version()))).isInstanceOf(BusinessException.class);
		var declined = service.decide(f.guest(), invitation.id(), f.guestActor(), new CoHostDecisionRequest("DECLINE", "Chưa phù hợp", invitation.version()));
		assertThat(declined.status()).isEqualTo(CoHostStatus.DECLINED);
		assertThat(service.invite(f.host(), f.event().getId(), f.hostActor(), new InviteCoHostRequest(f.guest(), "Mời lại")).id()).isNotEqualTo(invitation.id());
	}

	@Test
	void auditFailureRollsBackRemovalStaffAndSubcommitteeLeadTogether() {
		var f = fixture();
		var invited = service.invite(f.host(), f.event().getId(), f.hostActor(), new InviteCoHostRequest(f.guest(), ""));
		var accepted = service.decide(f.guest(), invited.id(), f.guestActor(), new CoHostDecisionRequest("ACCEPT", null, invited.version()));
		subService.addMember(f.host(), f.event().getId(), f.sub().getId(), f.hostActor(), new AddSubcommitteeMemberRequest(f.guestActor(), invited.id()));
		subService.setLead(f.host(), f.event().getId(), f.sub().getId(), f.hostActor(), new SetSubcommitteeLeadRequest(f.guestActor(), ""));
		AuditLog auditTarget = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit);
		doThrow(new IllegalStateException("Audit unavailable")).when(auditTarget).record(any());
		assertThatThrownBy(() -> service.remove(f.host(), f.event().getId(), invited.id(), f.hostActor(),
			new RemoveCoHostRequest("Kết thúc hợp tác", accepted.version()))).isInstanceOf(IllegalStateException.class);
		assertThat(service.list(f.host(), f.event().getId(), f.hostActor()).getFirst().status()).isEqualTo(CoHostStatus.ACCEPTED);
		assertThat(staff.findByEventIdAndLeftAtIsNull(f.event().getId())).hasSize(1);
		assertThat(subs.findByIdAndEventId(f.sub().getId(), f.event().getId()).orElseThrow().getLeadAccountId()).isEqualTo(f.guestActor());
	}

	private Fixture fixture() {
		UUID hostActor = UUID.randomUUID();
		UUID guestActor = UUID.randomUUID();
		LocalDate today = LocalDate.now(clock);
		UUID host = clubs.saveAndFlush(Club.found("CLB chủ " + UUID.randomUUID(), "CHU", "Học tập", "", today)).getId();
		UUID guest = clubs.saveAndFlush(Club.found("CLB khách " + UUID.randomUUID(), "KHACH", "Học tập", "", today)).getId();
		for (var item : new UUID[][] {{host, hostActor}, {guest, guestActor}}) {
			memberships.addFounder(item[0], item[1], today);
			var term = terms.startFirstTerm(item[0], today, item[1]);
			access.initializeRoles(item[0]);
			access.assignFounder(item[0], item[1], today, term.endOn());
		}
		Instant now = Instant.now(clock);
		var event = events.saveAndFlush(Event.create(host, "CLB chủ", "Hội thảo", "", now.plusSeconds(3600), now.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, null, null, false, false, EventStatus.APPROVED, hostActor, hostActor, hostActor));
		var sub = subs.save(EventSubcommittee.create(event.getId(), host, "Nội dung", "", null));
		return new Fixture(host, guest, hostActor, guestActor, event, sub);
	}

	private record Fixture(UUID host, UUID guest, UUID hostActor, UUID guestActor, Event event, EventSubcommittee sub) {
	}
}
