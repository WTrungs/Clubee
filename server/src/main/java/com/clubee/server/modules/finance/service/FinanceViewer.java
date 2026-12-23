package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;

record FinanceViewer(ClubSnapshot club, UUID accountId, Set<Permission> clubPermissions,
	Set<Permission> leadPermissions) {

	UUID clubId() {
		return club.id();
	}

	boolean has(Permission permission) {
		return clubPermissions.contains(permission);
	}

	boolean canViewFund(Fund fund) {
		return fund.isGeneral() || has(Permission.FIN_15);
	}

	boolean canViewRequests(Fund fund) {
		return has(Permission.FIN_15);
	}

	boolean canPropose(Fund fund, Permission permission) {
		return has(permission) || (fund.isGeneral() && leadPermissions.contains(permission));
	}

	boolean canApprove(Fund fund, Permission permission) {
		return has(permission);
	}

	boolean canViewTransaction(FinanceTransaction transaction, Fund fund, Fund target) {
		if (transaction.isPosted()) {
			return canViewFund(fund) || (target != null && canViewFund(target));
		}
		return canViewRequests(fund) || accountId.equals(transaction.getProposerId());
	}

	boolean canViewAdvance(Advance advance) {
		return has(Permission.FIN_15) || accountId.equals(advance.getRequesterId());
	}

	boolean canListAdvances(Fund fund, boolean hasOwnAdvance) {
		return has(Permission.FIN_15) || canPropose(fund, Permission.FIN_07) || hasOwnAdvance;
	}

	boolean canCancel(FinanceTransaction transaction) {
		return accountId.equals(transaction.getProposerId()) || has(Permission.FIN_04);
	}

}
