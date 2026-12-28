package com.clubee.server.modules.roster.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "member_invitation")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberInvitation extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 10)
	private InvitationKind kind;

	@Column(nullable = false, updatable = false, length = 64)
	private String token;

	@Column(updatable = false, length = 254)
	private String email;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant expiresAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	@Column(name = "revoked_by")
	private UUID revokedBy;

	@Column(name = "use_count", nullable = false)
	private int useCount;

	public static MemberInvitation link(UUID clubId, String token, UUID createdBy, Instant expiresAt) {
		return create(clubId, InvitationKind.LINK, token, null, createdBy, expiresAt);
	}

	public static MemberInvitation email(UUID clubId, String token, String email, UUID createdBy, Instant expiresAt) {
		return create(clubId, InvitationKind.EMAIL, token, Objects.requireNonNull(email), createdBy, expiresAt);
	}

	public InvitationStatus statusAt(Instant now) {
		if (revokedAt != null) {
			return InvitationStatus.REVOKED;
		}
		if (kind == InvitationKind.EMAIL && useCount > 0) {
			return InvitationStatus.USED;
		}
		return expiresAt.isAfter(now) ? InvitationStatus.ACTIVE : InvitationStatus.EXPIRED;
	}

	public boolean isFor(String accountEmail) {
		return kind == InvitationKind.LINK || email.equalsIgnoreCase(accountEmail);
	}

	public void revoke(UUID actorId, Instant at) {
		revokedBy = Objects.requireNonNull(actorId);
		revokedAt = Objects.requireNonNull(at);
	}

	private static MemberInvitation create(UUID clubId, InvitationKind kind, String token, String email,
		UUID createdBy, Instant expiresAt) {
		MemberInvitation invitation = new MemberInvitation();
		invitation.clubId = clubId;
		invitation.kind = kind;
		invitation.token = token;
		invitation.email = email;
		invitation.createdBy = createdBy;
		invitation.expiresAt = expiresAt;
		return invitation;
	}

}
