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
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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

	private final DepartmentQuery departments;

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

	Optional<ClubStanding> standingOf(UUID clubId, UUID accountId) {
		return clubAccess.standingOf(clubId, accountId).filter(ClubStanding::working);
	}

	boolean seesHidden(UUID clubId, UUID accountId) {
		return standingOf(clubId, accountId).filter(standing -> standing.has(Permission.DOC_04)).isPresent();
	}

	boolean can(Permission permission, UUID clubId, DocumentOwnerType ownerType, UUID ownerId, UUID accountId) {
		UUID departmentId = ownerType == DocumentOwnerType.DEPARTMENT ? ownerId : null;
		return standingOf(clubId, accountId)
			.filter(standing -> standing.has(permission, departmentId)
				|| ownerType == DocumentOwnerType.EVENT && ownerId != null
					&& eventScopeProvider.can(permission, clubId, "EVENT", ownerId, accountId))
			.isPresent();
	}

	boolean canManage(ClubDocument doc, UUID accountId) {
		return can(Permission.DOC_02, doc.getClubId(), doc.getOwnerType(), doc.getOwnerId(), accountId)
			|| can(Permission.DOC_03, doc.getClubId(), doc.getOwnerType(), doc.getOwnerId(), accountId);
	}

	List<DepartmentView> departmentsFor(ClubStanding standing) {
		return departments.findActive(standing.clubId()).stream()
			.filter(department -> standing.has(Permission.DOC_01, department.id()))
			.toList();
	}

	Optional<DepartmentView> activeDepartment(UUID clubId, UUID departmentId) {
		return departments.findActive(clubId).stream()
			.filter(department -> department.id().equals(departmentId))
			.findFirst();
	}

	boolean canViewDocument(ClubDocument doc, UUID viewerId) {
		if (seesHidden(doc.getClubId(), viewerId)) {
			return true;
		}
		if (doc.isHidden()) {
			return false;
		}
		return switch (doc.getVisibility()) {
			case CLUB -> true;
			case BOARD -> false;
			case OWNER -> {
				if (doc.getOwnerType() == DocumentOwnerType.CLUB) {
					yield true;
				}
				if (doc.getOwnerType() == DocumentOwnerType.DEPARTMENT) {
					yield membershipQuery.findCurrent(doc.getClubId(), viewerId)
						.filter(member -> doc.getOwnerId().equals(member.mainDepartmentId()))
						.isPresent();
				}
				if (doc.getOwnerType() == DocumentOwnerType.EVENT && doc.getOwnerId() != null) {
					yield eventScopeProvider.isEventParticipant(doc.getOwnerId(), viewerId);
				}
				yield false;
			}
		};
	}

	boolean canUploadVersion(ClubDocument doc, UUID accountId) {
		return !doc.isHidden() && isActiveMember(doc.getClubId(), accountId) && canViewDocument(doc, accountId)
			&& (doc.getCreatedBy().equals(accountId)
				|| can(Permission.DOC_02, doc.getClubId(), doc.getOwnerType(), doc.getOwnerId(), accountId));
	}

	boolean canHide(ClubDocument doc, UUID accountId) {
		return can(Permission.DOC_03, doc.getClubId(), doc.getOwnerType(), doc.getOwnerId(), accountId);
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
