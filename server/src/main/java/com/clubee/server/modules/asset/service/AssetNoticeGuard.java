package com.clubee.server.modules.asset.service;

import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.org.api.Permission;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssetNoticeGuard implements NotificationTargetGuard {

	static final String HIDDEN = "error.notification.assetLoanHidden";

	private final AssetLoanRepository loanRepository;

	private final AssetGuard guard;

	@Override
	public Set<NotificationTargetType> types() {
		return EnumSet.of(NotificationTargetType.ASSET_LOAN);
	}

	@Override
	public Optional<String> denialOf(UUID accountId, NotificationTarget target) {
		return QueryParams.uuid(target.id())
			.flatMap(id -> loanRepository.findByIdAndClubId(id, target.clubId()))
			.filter(loan -> !canView(loan, accountId))
			.map(loan -> HIDDEN);
	}

	private boolean canView(AssetLoan loan, UUID accountId) {
		return guard.isRosterMember(loan.getClubId(), accountId)
			&& (loan.getBorrowerId().equals(accountId) || guard.rightsOf(loan.getClubId(), accountId).contains(Permission.AST_05));
	}

}
