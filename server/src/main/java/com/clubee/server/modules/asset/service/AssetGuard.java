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
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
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

	boolean managesAssets(UUID clubId, UUID accountId) {
		return clubAccess.accessOf(clubId, accountId).can(PermissionKey.MANAGE_ASSETS);
	}

	void requireAssetManager(UUID clubId, UUID accountId) {
		if (!managesAssets(clubId, accountId)) {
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
