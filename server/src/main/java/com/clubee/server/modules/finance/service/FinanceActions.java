package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.org.api.Permission;
import java.util.ArrayList;
import java.util.List;

final class FinanceActions {

	static final String APPROVE = "APPROVE";

	static final String POST = "POST";

	private FinanceActions() {
	}

	static Permission approvalOf(FinanceTransaction transaction) {
		return transaction.isAdjustmentDecrease() ? Permission.FIN_06 : Permission.FIN_04;
	}

	static List<String> transactionActions(FinanceViewer viewer, FinanceTransaction transaction, Fund fund) {
		List<String> actions = new ArrayList<>();
		if (viewer.club().dissolved()) {
			return actions;
		}
		if (transaction.getStatus() == TransactionStatus.PROPOSED) {
			if (viewer.accountId().equals(transaction.getProposerId())) {
				actions.add("WITHDRAW");
			}
			else if (viewer.canApprove(fund, approvalOf(transaction))) {
				actions.add(APPROVE);
				actions.add("REJECT");
			}
		}
		if (transaction.isApprovedExpense() && viewer.has(Permission.FIN_03)) {
			actions.add(POST);
		}
		if (transaction.isApprovedExpense() && viewer.canCancel(transaction)) {
			actions.add("CANCEL");
		}
		if (viewer.has(Permission.FIN_05) && adjustable(transaction, fund)) {
			actions.add("ADJUST");
		}
		return actions;
	}

	static boolean needsAction(List<String> actions) {
		return actions.contains(APPROVE) || actions.contains(POST);
	}

	static boolean awaits(FinanceViewer viewer, FinanceTransaction transaction, Fund fund) {
		return viewer.canViewTransaction(transaction, fund, null)
			&& needsAction(transactionActions(viewer, transaction, fund));
	}

	static boolean adjustable(FinanceTransaction transaction, Fund fund) {
		return transaction.isPosted() && transaction.getType() != TransactionType.TRANSFER && fund.isOpen();
	}

	static List<String> fundActions(FinanceViewer viewer, Fund fund, boolean listsAdvances, boolean refundOnly,
		boolean settleable) {
		List<String> actions = new ArrayList<>();
		boolean open = fund.isOpen() && !viewer.club().dissolved();
		boolean proposesExpense = viewer.canPropose(fund, Permission.FIN_01);
		boolean proposesAdvance = viewer.canPropose(fund, Permission.FIN_07);
		if (open && viewer.has(Permission.FIN_02)) {
			actions.add("RECORD_INCOME");
		}
		if (open && proposesExpense) {
			actions.add("PROPOSE_EXPENSE");
		}
		if (open && !refundOnly && proposesAdvance) {
			actions.add("PROPOSE_ADVANCE");
		}
		if (proposesExpense || proposesAdvance || viewer.canViewRequests(fund)) {
			actions.add("VIEW_REQUESTS");
		}
		if (listsAdvances) {
			actions.add("VIEW_ADVANCES");
		}
		if (open && settleable && viewer.has(Permission.FIN_12)) {
			actions.add("SETTLE");
		}
		return actions;
	}

}
