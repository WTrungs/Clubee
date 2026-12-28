package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.org.api.Permission;
import java.util.ArrayList;
import java.util.List;

final class AdvanceActions {

	static final String APPROVE = "APPROVE";

	static final String DISBURSE = "DISBURSE";

	static final String DECIDE_LINES = "DECIDE_LINES";

	private AdvanceActions() {
	}

	static List<String> of(FinanceViewer viewer, Advance advance, Fund fund) {
		List<String> actions = new ArrayList<>();
		if (viewer.club().dissolved()) {
			return actions;
		}
		boolean requester = viewer.accountId().equals(advance.getRequesterId());
		if (advance.getStatus() == AdvanceStatus.PROPOSED && !requester
			&& viewer.canApprove(fund, Permission.FIN_08)) {
			actions.add(APPROVE);
			actions.add("REJECT");
		}
		if (advance.getStatus() == AdvanceStatus.APPROVED && fund.isOpen() && viewer.has(Permission.FIN_09)) {
			actions.add(DISBURSE);
		}
		if (advance.isHeld()) {
			if (requester) {
				actions.add("SUBMIT_SETTLEMENT");
			}
			if (viewer.has(Permission.FIN_09)) {
				actions.add(advance.getPendingLines() > 0 ? DECIDE_LINES : "CLOSE");
			}
		}
		return actions;
	}

	static boolean awaits(FinanceViewer viewer, Advance advance, Fund fund) {
		return viewer.canViewAdvance(advance, fund) && needsAction(of(viewer, advance, fund));
	}

	static boolean needsAction(List<String> actions) {
		return actions.contains(APPROVE) || actions.contains(DISBURSE) || actions.contains(DECIDE_LINES);
	}

}
