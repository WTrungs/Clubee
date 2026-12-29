package com.clubee.server.modules.asset.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssetNotices {

	private final Notifier notifier;

	private final AssetGuard guard;

	void requested(AssetLoan loan) {
		send(guard.assetManagerIds(loan.getClubId()), loan, loan.getBorrowerName() + " xin mượn " + whatOf(loan),
			loan.getPurpose(), loan.getBorrowerId());
	}

	void approved(AssetLoan loan, LocalDate today) {
		String due = DateText.date(loan.getDueOn());
		if (loan.isAwaitingPickup(today)) {
			tellBorrower(loan, "Đã duyệt cho bạn mượn " + whatOf(loan),
				"Nhận từ ngày " + DateText.date(loan.getBorrowOn()) + ", hạn trả ngày " + due + ".",
				loan.getDecidedBy());
		}
		else {
			tellBorrower(loan, "Đã giao " + whatOf(loan) + " cho bạn", "Hạn trả ngày " + due + ".",
				loan.getDecidedBy());
		}
	}

	void rejected(AssetLoan loan) {
		tellBorrower(loan, "Yêu cầu mượn " + loan.getAssetName() + " bị từ chối", loan.getRejectReason(),
			loan.getDecidedBy());
	}

	void returned(AssetLoan loan) {
		tellBorrower(loan, "CLB đã nhận lại " + whatOf(loan), null, loan.getReturnedBy());
	}

	void overdue(AssetLoan loan) {
		tellBorrower(loan, "Đã quá hạn trả " + whatOf(loan), "Hãy trả tài sản cho CLB sớm nhất có thể.", null);
		List<UUID> managers = guard.assetManagerIds(loan.getClubId()).stream()
			.filter(id -> !id.equals(loan.getBorrowerId()))
			.toList();
		send(managers, loan, loan.getBorrowerName() + " quá hạn trả " + whatOf(loan),
			"Hạn trả là ngày " + DateText.date(loan.getDueOn()) + ".", null);
	}

	private void tellBorrower(AssetLoan loan, String title, String body, UUID actorId) {
		send(List.of(loan.getBorrowerId()), loan, title, body, actorId);
	}

	private void send(Collection<UUID> recipients, AssetLoan loan, String title, String body, UUID actorId) {
		notifier.notify(recipients, new Notice(loan.getClubId(), NotificationCategory.ASSET, title, body,
			NotificationTarget.assetLoan(loan.getClubId(), loan.getId()), actorId));
	}

	private static String whatOf(AssetLoan loan) {
		return loan.getQuantity() + " " + loan.getAssetName();
	}

}
