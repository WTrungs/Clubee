package com.clubee.server.modules.member.service;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberInfo;
import com.clubee.server.modules.member.api.MemberInfoEntry;
import com.clubee.server.modules.member.api.MemberInfoField;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipStatusChanged;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.entity.MembershipInfoChange;
import com.clubee.server.modules.member.repository.MembershipInfoChangeRepository;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class MembershipLedgerService implements MembershipLedger {

	private final MembershipRepository memberships;

	private final MembershipInfoChangeRepository infoChanges;

	private final MembershipJournal journal;

	private final ApplicationEventPublisher events;

	@Override
	public MembershipRecord request(UUID clubId, UUID accountId, String introduction, UUID invitationId, Instant at) {
		Membership membership = memberships
			.saveAndFlush(Membership.request(clubId, accountId, introduction, invitationId, at));
		journal.statusChanged(membership, null, accountId, null, at);
		return MembershipRecordsService.toRecord(membership);
	}

	@Override
	public MembershipRecord admit(UUID clubId, UUID accountId, MemberStatus status, MainDepartment department,
		MembershipChange change) {
		Membership membership = memberships.saveAndFlush(
			Membership.admit(clubId, accountId, status, department.id(), change.on(), change.at()));
		journal.openStint(membership, department, change.on(), change.actorId(), change.at());
		journal.statusChanged(membership, null, change.actorId(), change.reason(), change.at());
		return MembershipRecordsService.toRecord(membership);
	}

	@Override
	public MembershipRecord approve(UUID membershipId, MemberStatus status, MainDepartment department,
		MembershipChange change) {
		Membership membership = require(membershipId);
		MemberStatus from = membership.getStatus();
		membership.approve(status, department.id(), change.on());
		memberships.saveAndFlush(membership);
		journal.openStint(membership, department, change.on(), change.actorId(), change.at());
		journal.statusChanged(membership, from, change.actorId(), change.reason(), change.at());
		return MembershipRecordsService.toRecord(membership);
	}

	@Override
	public MembershipRecord changeStatus(UUID membershipId, MemberStatus status, MembershipChange change) {
		Membership membership = require(membershipId);
		MemberStatus from = membership.getStatus();
		membership.changeStatus(status);
		memberships.saveAndFlush(membership);
		journal.statusChanged(membership, from, change.actorId(), change.reason(), change.at());
		publish(membership, from, change);
		return MembershipRecordsService.toRecord(membership);
	}

	@Override
	public MembershipRecord leave(UUID membershipId, MembershipExit exitKind, MembershipChange change) {
		Membership membership = require(membershipId);
		MemberStatus from = membership.getStatus();
		membership.leave(exitKind, change.reason(), change.on());
		memberships.saveAndFlush(membership);
		journal.closeStint(membership, change.on());
		journal.statusChanged(membership, from, change.actorId(), change.reason(), change.at());
		publish(membership, from, change);
		return MembershipRecordsService.toRecord(membership);
	}

	@Override
	public MembershipRecord transfer(UUID membershipId, MainDepartment department, MembershipChange change) {
		Membership membership = require(membershipId);
		journal.closeStint(membership, change.on().minusDays(1));
		membership.assignMainDepartment(department.id());
		memberships.saveAndFlush(membership);
		journal.openStint(membership, department, change.on(), change.actorId(), change.at());
		return MembershipRecordsService.toRecord(membership);
	}

	@Override
	public List<MemberInfoEntry> updateInfo(UUID membershipId, MemberInfo info, UUID actorId, Instant at) {
		Membership membership = require(membershipId);
		PersonName actor = journal.nameOf(actorId);
		List<MemberInfoEntry> changes = new ArrayList<>();
		compare(changes, MemberInfoField.DISPLAY_TITLE, membership.getDisplayTitle(), info.displayTitle(), actor, at);
		compare(changes, MemberInfoField.INTERNAL_NOTE, membership.getInternalNote(), info.internalNote(), actor, at);
		compare(changes, MemberInfoField.JOINED_ON, membership.getJoinedOn(), info.joinedOn(), actor, at);
		if (changes.isEmpty()) {
			return List.of();
		}
		membership.changeInfo(info.displayTitle(), info.internalNote(), info.joinedOn());
		memberships.saveAndFlush(membership);
		changes.forEach(change -> infoChanges.saveAndFlush(MembershipInfoChange.of(membershipId, actor,
			change.field(), change.from(), change.to(), at)));
		return List.copyOf(changes);
	}

	private static void compare(List<MemberInfoEntry> changes, MemberInfoField field, Object from, Object to,
		PersonName actor, Instant at) {
		if (!Objects.equals(from, to)) {
			changes.add(new MemberInfoEntry(at, actor, field, text(from), text(to)));
		}
	}

	private static String text(Object value) {
		return value == null ? null : value.toString();
	}

	private void publish(Membership membership, MemberStatus from, MembershipChange change) {
		events.publishEvent(new MembershipStatusChanged(membership.getClubId(), membership.getId(),
			membership.getAccountId(), change.actorId(), from, membership.getStatus(), change.reason(), change.at()));
	}

	private Membership require(UUID membershipId) {
		return memberships.findById(membershipId)
			.orElseThrow(() -> new IllegalStateException("Missing membership: " + membershipId));
	}

}
