package com.clubee.server.modules.asset.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssetGuard {

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final AccountDirectory accountDirectory;

	private final MemberDepartments memberDepartments;

	MembershipView requireRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	boolean isRosterMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub).isPresent();
	}

	boolean isActiveMember(UUID clubId, UUID accountId) {
		return membershipQuery.findCurrent(clubId, accountId)
			.map(view -> view.status() == MemberStatus.ACTIVE || view.status() == MemberStatus.PROBATION)
			.orElse(false);
	}

	void requireActiveMember(UUID clubId, UUID accountId, String detailKey) {
		if (!isActiveMember(clubId, accountId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
		}
	}

	List<UUID> workingMemberIds(UUID clubId) {
		return membershipQuery.findWorkingByClub(clubId).stream().map(MembershipView::accountId).toList();
	}

	Set<UUID> assetManagerIds(UUID clubId) {
		return clubAccess.holdersOf(clubId, Permission.AST_02, AccessScope.club());
	}

	Set<Permission> rightsOf(UUID clubId, UUID accountId) {
		return clubAccess.standingOf(clubId, accountId)
			.filter(ClubStanding::working)
			.map(ClubStanding::permissions)
			.orElse(Set.of());
	}

	Map<UUID, String> departmentNamesOf(UUID clubId, Collection<UUID> accountIds) {
		return memberDepartments.namesOf(clubId, accountIds);
	}

	void require(Permission permission, UUID clubId, UUID accountId) {
		if (!rightsOf(clubId, accountId).contains(permission)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.asset.forbidden.manage");
		}
	}

	String fullNameOf(UUID accountId) {
		PersonName person = accountDirectory.namesOf(Set.of(accountId)).get(accountId);
		return person == null ? "" : person.fullName();
	}

	Map<UUID, AssetPersonRef> personRefsOf(Collection<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		return accountDirectory.namesOf(accountIds).entrySet().stream()
			.collect(Collectors.toMap(
				Map.Entry::getKey,
				entry -> new AssetPersonRef(entry.getKey(), entry.getValue().fullName())));
	}

	static void requireVersion(Long requested, long current, String detailKey) {
		if (!Objects.equals(requested, current)) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

}
