package com.clubee.server.modules.document.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.document.entity.ClubDocument;
import com.clubee.server.modules.document.entity.DocumentOwnerType;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DocumentGuard {

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	private final EventTaskScopeProvider eventScopeProvider;

	MembershipView requireRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	boolean isActiveMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(v -> v.status() == MemberStatus.ACTIVE || v.status() == MemberStatus.PROBATION)
			.orElse(false);
	}

	boolean isBoardMember(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && clubAccess.accessOf(clubId, accountId).isBoardMember();
	}

	boolean canManageClubDocuments(UUID clubId, UUID accountId) {
		return isActiveMember(clubId, accountId) && clubAccess.accessOf(clubId, accountId).can(PermissionKey.MANAGE_DOCUMENTS);
	}

	boolean canManageInOwner(UUID clubId, DocumentOwnerType ownerType, UUID ownerId, UUID accountId) {
		if (!isActiveMember(clubId, accountId)) {
			return false;
		}
		if (ownerType == DocumentOwnerType.CLUB) {
			return canManageClubDocuments(clubId, accountId);
		}
		if (ownerType == DocumentOwnerType.EVENT && ownerId != null) {
			return canManageClubDocuments(clubId, accountId)
				|| eventScopeProvider.canManageEventScope(clubId, "EVENT", ownerId, accountId, false);
		}
		return false;
	}

	boolean canViewDocument(ClubDocument doc, UUID viewerId) {
		if (doc.isHidden()) {
			return isBoardMember(doc.getClubId(), viewerId);
		}
		if (isBoardMember(doc.getClubId(), viewerId)) {
			return true;
		}
		return switch (doc.getVisibility()) {
			case CLUB -> true;
			case BOARD -> false;
			case OWNER -> {
				if (doc.getOwnerType() == DocumentOwnerType.CLUB) {
					yield true;
				}
				if (doc.getOwnerType() == DocumentOwnerType.EVENT && doc.getOwnerId() != null) {
					yield eventScopeProvider.isEventParticipant(doc.getOwnerId(), viewerId);
				}
				yield false;
			}
		};
	}

	boolean canUploadVersion(ClubDocument doc, UUID accountId) {
		if (doc.isHidden() || !isActiveMember(doc.getClubId(), accountId)) {
			return false;
		}
		if (canManageInOwner(doc.getClubId(), doc.getOwnerType(), doc.getOwnerId(), accountId)) {
			return true;
		}
		return doc.getCreatedBy().equals(accountId) && canViewDocument(doc, accountId);
	}

	String fullNameOf(UUID accountId) {
		PersonName person = accountDirectory.namesOf(List.of(accountId)).get(accountId);
		return person == null ? "" : person.fullName();
	}

	static void requireVersion(Long requested, long current) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.document.version");
		}
	}

}
