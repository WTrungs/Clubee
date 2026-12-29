package com.clubee.server.modules.member.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberInfoField;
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
@Table(name = "membership_info_change")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MembershipInfoChange extends BaseEntity {

	@Column(name = "membership_id", nullable = false, updatable = false)
	private UUID membershipId;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Column(name = "actor_name", nullable = false, updatable = false, length = 100)
	private String actorName;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private MemberInfoField field;

	@Column(name = "from_value", updatable = false, length = 1000)
	private String fromValue;

	@Column(name = "to_value", updatable = false, length = 1000)
	private String toValue;

	@Column(name = "occurred_at", nullable = false, updatable = false)
	private Instant occurredAt;

	public static MembershipInfoChange of(UUID membershipId, PersonName actor, MemberInfoField field, String from,
		String to, Instant at) {
		MembershipInfoChange change = new MembershipInfoChange();
		change.membershipId = membershipId;
		change.actorId = actor.id();
		change.actorName = actor.fullName();
		change.field = field;
		change.fromValue = from;
		change.toValue = to;
		change.occurredAt = at;
		return change;
	}

}
