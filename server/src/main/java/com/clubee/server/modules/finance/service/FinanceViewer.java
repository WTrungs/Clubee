package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.org.api.Permission;
import java.util.Set;
import java.util.UUID;

record FinanceViewer(ClubSnapshot club, UUID accountId, boolean member, Set<Permission> clubPermissions,
	Set<Permission> leadPermissions, EventFundAccess events) {

	UUID clubId() {
		return club.id();
	}

	boolean has(Permission permission) {
		return clubPermissions.contains(permission);
	}

	boolean canViewFund(Fund fund) {
		if (fund.isGeneral()) {
			return member;
		}
		return has(Permission.FIN_15) || events.visibleEventIds().contains(fund.getEventId());
	}

	boolean leads(Fund fund) {
		return !fund.isGeneral() && events.ledEventIds().contains(fund.getEventId());
	}

	boolean canViewRequests(Fund fund) {
		return has(Permission.FIN_15) || leads(fund);
	}

	boolean canPropose(Fund fund, Permission permission) {
		return has(permission) || (fund.isGeneral() ? leadPermissions.contains(permission) : leads(fund));
	}

	boolean canApprove(Fund fund, Permission permission) {
		return has(permission);
	}

	boolean canViewTransaction(FinanceTransaction transaction, Fund fund, Fund target) {
		if (transaction.isPosted()) {
			return canViewFund(fund) || (target != null && canViewFund(target));
		}
		return canViewRequests(fund) || (member && accountId.equals(transaction.getProposerId()));
	}

	boolean canViewAdvance(Advance advance, Fund fund) {
		return canViewRequests(fund) || (member && accountId.equals(advance.getRequesterId()));
	}

	boolean canListAdvances(Fund fund, boolean hasOwnAdvance) {
		return canViewRequests(fund) || canPropose(fund, Permission.FIN_07) || hasOwnAdvance;
	}

	boolean canCancel(FinanceTransaction transaction) {
		return accountId.equals(transaction.getProposerId()) || has(Permission.FIN_04);
	}

}
