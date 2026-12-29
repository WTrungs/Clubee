package com.clubee.server.modules.finance.service;

import com.clubee.server.common.text.MoneyText;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceLine;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FinanceNotices {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final Notifier notifier;

	private final ClubAccess clubAccess;

	private final FinanceViews views;

	private final FundEvents fundEvents;

	void expenseProposed(FinanceTransaction transaction, Fund fund, UUID actorId) {
		transaction(holders(transaction.getClubId(), Permission.FIN_04), transaction,
			"Khoản chi cần duyệt: " + transaction.getDescription(), actorId, MoneyText.format(transaction.getAmount())
				+ " từ " + fundEvents.nameOf(fund) + ", đề xuất bởi " + name(actorId) + ".");
	}

	void decreaseProposed(FinanceTransaction adjustment, FinanceTransaction original, Fund fund, UUID actorId) {
		transaction(holders(adjustment.getClubId(), Permission.FIN_06), adjustment,
			"Điều chỉnh giảm quỹ cần duyệt: " + original.getDescription(), actorId,
			"Giảm " + MoneyText.format(adjustment.getAmount()) + " ở " + fundEvents.nameOf(fund) + ". Lý do: "
				+ adjustment.getDescription());
	}

	void rejected(FinanceTransaction transaction, UUID actorId, String reason) {
		String kind = transaction.getType() == TransactionType.ADJUSTMENT ? "Điều chỉnh giảm quỹ" : "Khoản chi";
		transaction(List.of(transaction.getProposerId()), transaction,
			kind + " bị từ chối: " + transaction.getDescription(), actorId, "Lý do: " + reason);
	}

	void decreaseApproved(FinanceTransaction transaction, UUID actorId) {
		transaction(List.of(transaction.getProposerId()), transaction,
			"Điều chỉnh giảm quỹ đã được duyệt và ghi sổ: " + transaction.getDescription(), actorId, null);
	}

	void expenseApproved(FinanceTransaction transaction, UUID actorId) {
		transaction(List.of(transaction.getProposerId()), transaction,
			"Khoản chi đã được duyệt: " + transaction.getDescription(), actorId, null);
		transaction(without(holders(transaction.getClubId(), Permission.FIN_03), transaction.getProposerId()),
			transaction, "Khoản chi chờ ghi sổ: " + transaction.getDescription(), actorId,
			MoneyText.format(transaction.getAmount()) + ", duyệt bởi " + name(actorId) + ".");
	}

	void posted(FinanceTransaction transaction, UUID actorId) {
		transaction(List.of(transaction.getProposerId()), transaction,
			"Khoản chi đã được ghi sổ: " + transaction.getDescription(), actorId, null);
	}

	void supplementProposed(FinanceTransaction original, FinanceTransaction supplement, long excess, UUID actorId) {
		String body = "Chi thực tế vượt " + MoneyText.format(excess) + " so với số đã duyệt của \""
			+ original.getDescription() + "\".";
		transaction(without(holders(original.getClubId(), Permission.FIN_04), original.getProposerId()), supplement,
			"Khoản chi bổ sung cần duyệt: " + original.getDescription(), actorId, body);
		transaction(List.of(original.getProposerId()), supplement,
			"Khoản chi của bạn vượt số đã duyệt: " + original.getDescription(), actorId,
			body + " Phần vượt chờ duyệt bổ sung.");
	}

	void cancelled(FinanceTransaction transaction, UUID actorId, String reason) {
		Set<UUID> recipients = new LinkedHashSet<>();
		recipients.add(transaction.getProposerId());
		if (transaction.getApproverId() != null) {
			recipients.add(transaction.getApproverId());
		}
		recipients.addAll(holders(transaction.getClubId(), Permission.FIN_03));
		transaction(recipients, transaction, "Khoản chi đã bị hủy: " + transaction.getDescription(), actorId,
			"Lý do: " + reason);
	}

	void advanceProposed(Advance advance, Fund fund, UUID actorId) {
		advance(holders(advance.getClubId(), Permission.FIN_08), advance,
			"Tạm ứng chờ duyệt: " + advance.getPurpose(), actorId, name(advance.getRequesterId()) + " đề xuất "
				+ MoneyText.format(advance.getAmount()) + " từ " + fundEvents.nameOf(fund) + ".");
	}

	void advanceApproved(Advance advance, Fund fund, UUID actorId) {
		advance(List.of(advance.getRequesterId()), advance, "Tạm ứng đã được duyệt: " + advance.getPurpose(),
			actorId, "Chờ Thủ quỹ ghi đã ứng.");
		advance(holders(advance.getClubId(), Permission.FIN_09), advance,
			"Tạm ứng chờ ghi đã ứng: " + advance.getPurpose(), actorId,
			MoneyText.format(advance.getAmount()) + " từ " + fundEvents.nameOf(fund) + ".");
	}

	void advanceRejected(Advance advance, UUID actorId, String reason) {
		advance(List.of(advance.getRequesterId()), advance, "Tạm ứng bị từ chối: " + advance.getPurpose(), actorId,
			"Lý do: " + reason);
	}

	void advanceDisbursed(Advance advance, UUID actorId) {
		advance(List.of(advance.getRequesterId()), advance, "Đã nhận tạm ứng: " + advance.getPurpose(), actorId,
			MoneyText.format(advance.getAmount()) + ". Quyết toán trước " + DATE.format(advance.getSettleBy()) + ".");
	}

	void lineSubmitted(Advance advance, AdvanceLine line, UUID actorId) {
		advance(holders(advance.getClubId(), Permission.FIN_09), advance,
			"Chứng từ quyết toán chờ xác nhận: " + advance.getPurpose(), actorId, name(actorId) + " nộp "
				+ MoneyText.format(line.getAmount()) + " (" + line.getDescription() + ").");
	}

	void lineDecided(Advance advance, AdvanceLine line, boolean confirmed, String note, UUID actorId) {
		String amount = MoneyText.format(line.getAmount()) + " (" + line.getDescription() + ").";
		advance(List.of(advance.getRequesterId()), advance,
			(confirmed ? "Chứng từ quyết toán đã được xác nhận: " : "Chứng từ quyết toán bị trả lại: ")
				+ advance.getPurpose(),
			actorId, confirmed ? amount : amount + " Lý do: " + note + ". Nộp lại bằng lần nộp mới.");
	}

	void topUpProposed(Advance advance, FinanceTransaction topUp, Fund fund, UUID actorId) {
		transaction(without(holders(advance.getClubId(), Permission.FIN_08), advance.getRequesterId()), topUp,
			"Khoản chi cần duyệt: " + topUp.getDescription(), actorId, MoneyText.format(topUp.getAmount()) + " từ "
				+ fundEvents.nameOf(fund) + ", phần chi vượt tạm ứng.");
	}

	void advanceSettled(Advance advance, long difference, UUID actorId) {
		String outcome = difference > 0 ? "Đã nhận lại " + MoneyText.format(difference) + " tiền thừa."
			: difference < 0 ? "Phần chi vượt " + MoneyText.format(-difference) + " chờ ban chủ nhiệm duyệt."
				: "Số chi khớp số đã ứng.";
		advance(List.of(advance.getRequesterId()), advance, "Tạm ứng đã quyết toán: " + advance.getPurpose(),
			actorId, outcome);
	}

	void advanceDueSoon(Advance advance) {
		advance(List.of(advance.getRequesterId()), advance,
			"Tạm ứng sắp tới hạn quyết toán: " + advance.getPurpose(), null, MoneyText.format(advance.getAmount())
				+ ", hạn " + DATE.format(advance.getSettleBy()) + ".");
	}

	void advanceOverdue(Advance advance, boolean tellRequester) {
		Set<UUID> recipients = new LinkedHashSet<>();
		if (tellRequester) {
			recipients.add(advance.getRequesterId());
		}
		recipients.addAll(holders(advance.getClubId(), Permission.FIN_09));
		advance(recipients, advance, "Tạm ứng quá hạn quyết toán: " + advance.getPurpose(), null,
			name(advance.getRequesterId()) + ", " + MoneyText.format(advance.getAmount()) + ", hạn "
				+ DATE.format(advance.getSettleBy()) + ".");
	}

	void duesOpened(DuesCampaign campaign, Collection<DuesItem> items, UUID actorId) {
		for (DuesItem item : items) {
			if (item.getAmountDue() > 0) {
				dues(item.getAccountId(), campaign, "Đóng quỹ: " + campaign.getName(), actorId,
					"Mức của bạn " + MoneyText.format(item.getAmountDue()) + ", hạn nộp "
						+ DATE.format(campaign.getDueOn()) + ".");
			}
		}
	}

	void duesPaid(DuesCampaign campaign, DuesItem item, long amount, UUID actorId) {
		long left = item.owed();
		dues(item.getAccountId(), campaign, "Đã ghi nhận nộp quỹ: " + campaign.getName(), actorId,
			left > 0 ? "Đã nhận " + MoneyText.format(amount) + ", còn thiếu " + MoneyText.format(left) + "."
				: "Đã nhận " + MoneyText.format(amount) + ". Bạn đã nộp đủ.");
	}

	void duesDueSoon(DuesCampaign campaign, DuesItem item) {
		dues(item.getAccountId(), campaign, "Sắp tới hạn đóng quỹ: " + campaign.getName(), null, "Bạn còn thiếu "
			+ MoneyText.format(item.owed()) + ", hạn nộp " + DATE.format(campaign.getDueOn()) + ".");
	}

	void duesOverdue(DuesCampaign campaign, DuesItem item) {
		dues(item.getAccountId(), campaign, "Quá hạn đóng quỹ: " + campaign.getName(), null, "Bạn còn thiếu "
			+ MoneyText.format(item.owed()) + ", hạn nộp đã qua ngày " + DATE.format(campaign.getDueOn()) + ".");
	}

	void shareReceived(UUID receivingClubId, String title, String note, UUID actorId) {
		notifier.notify(holders(receivingClubId, Permission.EVT_13), new Notice(receivingClubId,
			NotificationCategory.FINANCE, title, note.isEmpty() ? null : note,
			NotificationTarget.eventShared(receivingClubId), actorId));
	}

	private void transaction(Collection<UUID> recipients, FinanceTransaction transaction, String title, UUID actorId,
		String body) {
		notifier.notify(recipients, new Notice(transaction.getClubId(), NotificationCategory.FINANCE, title, body,
			NotificationTarget.finance(transaction.getClubId(), transaction.getId()), actorId));
	}

	private void advance(Collection<UUID> recipients, Advance advance, String title, UUID actorId, String body) {
		notifier.notify(recipients, new Notice(advance.getClubId(), NotificationCategory.FINANCE, title, body,
			NotificationTarget.advance(advance.getClubId(), advance.getId()), actorId));
	}

	private void dues(UUID recipient, DuesCampaign campaign, String title, UUID actorId, String body) {
		notifier.notify(List.of(recipient), new Notice(campaign.getClubId(), NotificationCategory.FINANCE, title,
			body, NotificationTarget.dues(campaign.getClubId(), campaign.getId()), actorId));
	}

	private Set<UUID> holders(UUID clubId, Permission permission) {
		return clubAccess.holdersOf(clubId, permission, AccessScope.club());
	}

	private static List<UUID> without(Collection<UUID> recipients, UUID excluded) {
		return recipients.stream().filter(id -> !id.equals(excluded)).toList();
	}

	private String name(UUID accountId) {
		return views.person(accountId).fullName();
	}

}
