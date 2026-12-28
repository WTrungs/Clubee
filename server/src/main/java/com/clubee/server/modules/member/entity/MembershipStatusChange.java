package com.clubee.server.modules.member.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "membership_status_change")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MembershipStatusChange extends BaseEntity {

	@Column(name = "membership_id", nullable = false, updatable = false)
	private UUID membershipId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "person_name", nullable = false, updatable = false, length = 100)
	private String personName;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Column(name = "actor_name", nullable = false, updatable = false, length = 100)
	private String actorName;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", updatable = false, length = 20)
	private MemberStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", nullable = false, updatable = false, length = 20)
	private MemberStatus toStatus;

	@Column(updatable = false, length = 500)
	private String reason;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	public static MembershipStatusChange of(Membership membership, PersonName person, PersonName actor,
		MemberStatus from, MemberStatus to, String reason, Instant at) {
		MembershipStatusChange change = new MembershipStatusChange();
		change.membershipId = membership.getId();
		change.clubId = membership.getClubId();
		change.accountId = membership.getAccountId();
		change.personName = person.fullName();
		change.actorId = actor.id();
		change.actorName = actor.fullName();
		change.fromStatus = from;
		change.toStatus = to;
		change.reason = reason;
		change.occurredAt = at;
		return change;
	}

	public void backdate(Instant at) {
		this.occurredAt = at;
	}

}
