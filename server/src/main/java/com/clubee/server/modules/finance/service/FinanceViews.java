package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileView;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.dto.FileRefResponse;
import com.clubee.server.modules.finance.dto.FundDetailResponse;
import com.clubee.server.modules.finance.dto.FundEventRefResponse;
import com.clubee.server.modules.finance.dto.FundSummaryResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.TransactionDetailResponse;
import com.clubee.server.modules.finance.dto.TransactionRefResponse;
import com.clubee.server.modules.finance.dto.TransactionSummaryResponse;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AttachmentPurpose;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FinanceViews {

	private static final String MISSING_PERSON = "Người dùng không còn tồn tại";

	private static final String MISSING_FILE = "Tệp đính kèm";

	private static final Set<AttachmentPurpose> CREATION_PURPOSES = EnumSet.of(AttachmentPurpose.CREATION,
		AttachmentPurpose.SETTLEMENT);

	private static final Set<AttachmentPurpose> RECEIPT_PURPOSES = EnumSet.of(AttachmentPurpose.RECEIPT);

	private final FundRepository fundRepository;

	private final FinanceTransactionRepository transactionRepository;

	private final FinanceAttachmentRepository attachmentRepository;

	private final AccountDirectory accountDirectory;

	private final FileStorage fileStorage;

	private final ClubQuery clubQuery;

	private final AdvanceRepository advanceRepository;

	private final FundEvents fundEvents;

	Map<UUID, PersonRefResponse> people(Collection<UUID> accountIds) {
		Set<UUID> ids = accountIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
		Map<UUID, PersonName> names = ids.isEmpty() ? Map.of() : accountDirectory.namesOf(ids);
		return ids.stream().collect(Collectors.toMap(Function.identity(), id -> {
			PersonName name = names.get(id);
			return new PersonRefResponse(id, name == null ? MISSING_PERSON : name.fullName());
		}));
	}

	PersonRefResponse person(UUID accountId) {
		return accountId == null ? null : people(List.of(accountId)).get(accountId);
	}

	FundSummaryResponse fundSummary(FinanceViewer viewer, Fund fund, FundEvent event) {
		return new FundSummaryResponse(fund.getId(), fund.getKind(), FundEvents.nameOf(fund, event), eventRef(event),
			fund.getStatus(),
			transactionRepository.balanceOf(fund.getId()), requestActionCount(viewer, fund)
				+ advanceActionCount(viewer, fund, advanceRepository.findByFundId(fund.getId())));
	}

	FundDetailResponse fundDetail(FinanceViewer viewer, Fund fund) {
		ClubFinanceSettings settings = clubQuery.financeSettingsOf(fund.getClubId());
		FundEvent event = fundEvents.eventOf(fund).orElse(null);
		boolean refundOnly = FundEvents.refundOnly(fund, event);
		int requests = requestActionCount(viewer, fund);
		List<Advance> fundAdvances = advanceRepository.findByFundId(fund.getId());
		int advances = advanceActionCount(viewer, fund, fundAdvances);
		boolean listsAdvances = viewer.canListAdvances(fund,
			fundAdvances.stream().anyMatch(advance -> viewer.accountId().equals(advance.getRequesterId())));
		long openAdvances = fundAdvances.stream().filter(Advance::isOpen).count();
		long pending = transactionRepository.countByFundIdAndStatusIn(fund.getId(), TransactionStatus.PENDING);
		boolean settleable = SettlementRules.blockerOf(fund, event, openAdvances, pending).isEmpty();
		return new FundDetailResponse(fund.getId(), fund.getKind(), FundEvents.nameOf(fund, event), eventRef(event),
			fund.getStatus(), transactionRepository.balanceOf(fund.getId()), requests + advances,
			settings.expenseReceiptThreshold(), refundOnly, viewer.canViewRequests(fund) ? pending : null,
			fund.getSettledAt(), person(fund.getSettledBy()), fundEvents.coHostsOf(fund),
			settings.advanceSettleDays(), listsAdvances ? openAdvances : null,
			FinanceActions.fundActions(viewer, fund, listsAdvances, refundOnly, settleable), fund.getVersion(),
			new FundDetailResponse.ActionCounts(requests, advances));
	}

	private static FundEventRefResponse eventRef(FundEvent event) {
		return event == null ? null : new FundEventRefResponse(event.id(), event.name(), event.status());
	}

	List<TransactionSummaryResponse> summaries(FinanceViewer viewer, List<FinanceTransaction> transactions,
		UUID perspectiveFundId) {
		Map<UUID, Fund> funds = fundsOf(transactions);
		Map<UUID, String> fundNames = fundEvents.namesOf(funds.values());
		Map<UUID, PersonRefResponse> people = people(
			transactions.stream().map(FinanceTransaction::getProposerId).toList());
		return transactions.stream()
			.map(transaction -> summary(viewer, transaction, funds.get(transaction.getFundId()),
				fundNames.get(transaction.getFundId()), people.get(transaction.getProposerId()), perspectiveFundId))
			.toList();
	}

	TransactionDetailResponse detail(FinanceViewer viewer, FinanceTransaction transaction, UUID perspectiveFundId) {
		Fund fund = fundRepository.findByIdAndClubId(transaction.getFundId(), transaction.getClubId()).orElseThrow();
		Map<UUID, PersonRefResponse> people = people(Stream.of(transaction.getProposerId(),
			transaction.getApproverId(), transaction.getPosterId(), transaction.getCancelledBy()).toList());
		List<FinanceAttachment> attachments = attachmentRepository.findByTransactionIdIn(List.of(transaction.getId()));
		Map<UUID, StoredFileView> files = filesOf(attachments);
		List<String> actions = FinanceActions.transactionActions(viewer, transaction, fund);
		TransactionRefResponse original = transaction.getOriginalId() == null ? null
			: visibleRefs(viewer, fund, transactionRepository.findByIdIn(List.of(transaction.getOriginalId())))
				.stream().findFirst().orElse(null);
		TransactionRefResponse supplementOf = transaction.getSupplementOfId() == null ? null
			: visibleRefs(viewer, fund, transactionRepository.findByIdIn(List.of(transaction.getSupplementOfId())))
				.stream().findFirst().orElse(null);
		String counterpart = transaction.getTargetFundId() == null ? null
			: fundRepository.findByIdIn(List.of(transaction.getTargetFundId())).stream().findFirst()
				.map(fundEvents::nameOf).orElse(null);
		return new TransactionDetailResponse(transaction.getId(), transaction.getFundId(), fundEvents.nameOf(fund),
			transaction.getType(), transaction.flowFor(perspectiveFundId), transaction.getAmount(),
			transaction.getCategory(), transaction.getDescription(), transaction.getOccurredOn(),
			transaction.getStatus(), people.get(transaction.getProposerId()), transaction.getOriginalId(),
			transaction.getCreatedAt(), FinanceActions.needsAction(actions), transaction.getAdvanceId(),
			people.get(transaction.getApproverId()), people.get(transaction.getPosterId()),
			fileRefs(attachments, files, CREATION_PURPOSES), fileRefs(attachments, files, RECEIPT_PURPOSES),
			transaction.getApprovedAmount(), transaction.getActualAmount(), transaction.getPostNote(), supplementOf,
			visibleRefs(viewer, fund, transactionRepository.findBySupplementOfIdOrderBySortAtAsc(transaction.getId())),
			original,
			visibleRefs(viewer, fund, transactionRepository.findByOriginalIdOrderBySortAtAsc(transaction.getId())),
			counterpart, transaction.getRejectionReason(), transaction.getDecidedAt(), transaction.getPostedAt(),
			people.get(transaction.getCancelledBy()), transaction.getCancelledAt(),
			transaction.getCancellationReason(), actions, transaction.getVersion());
	}

	private TransactionSummaryResponse summary(FinanceViewer viewer, FinanceTransaction transaction, Fund fund,
		String fundName, PersonRefResponse proposer, UUID perspectiveFundId) {
		List<String> actions = FinanceActions.transactionActions(viewer, transaction, fund);
		return new TransactionSummaryResponse(transaction.getId(), transaction.getFundId(), fundName,
			transaction.getType(), transaction.flowFor(perspectiveFundId), transaction.getAmount(),
			transaction.getCategory(), transaction.getDescription(), transaction.getOccurredOn(),
			transaction.getStatus(), proposer, transaction.getOriginalId(), transaction.getCreatedAt(),
			FinanceActions.needsAction(actions));
	}

	private static int advanceActionCount(FinanceViewer viewer, Fund fund, List<Advance> advances) {
		return (int) advances.stream()
			.filter(advance -> AdvanceActions.needsAction(AdvanceActions.of(viewer, advance, fund)))
			.count();
	}

	private int requestActionCount(FinanceViewer viewer, Fund fund) {
		return (int) transactionRepository.findByFundIdAndStatusIn(fund.getId(), TransactionStatus.PENDING).stream()
			.filter(transaction -> FinanceActions.needsAction(FinanceActions.transactionActions(viewer, transaction,
				fund)))
			.count();
	}

	private List<TransactionRefResponse> visibleRefs(FinanceViewer viewer, Fund fund,
		List<FinanceTransaction> transactions) {
		return transactions.stream()
			.filter(candidate -> viewer.canViewTransaction(candidate, fund, null))
			.map(candidate -> new TransactionRefResponse(candidate.getId(), candidate.getType(),
				candidate.getDirection(), candidate.getAmount(), candidate.getDescription(), candidate.getStatus()))
			.toList();
	}

	private Map<UUID, Fund> fundsOf(List<FinanceTransaction> transactions) {
		Set<UUID> ids = new HashSet<>();
		transactions.forEach(transaction -> ids.add(transaction.getFundId()));
		if (ids.isEmpty()) {
			return Map.of();
		}
		return fundRepository.findByIdIn(ids).stream().collect(Collectors.toMap(Fund::getId, Function.identity()));
	}

	Map<UUID, StoredFileView> filesOf(List<FinanceAttachment> attachments) {
		if (attachments.isEmpty()) {
			return Map.of();
		}
		return fileStorage.describe(attachments.stream().map(FinanceAttachment::getFileId).toList()).stream()
			.collect(Collectors.toMap(StoredFileView::id, Function.identity()));
	}

	static List<FileRefResponse> fileRefs(List<FinanceAttachment> attachments, Map<UUID, StoredFileView> files,
		Set<AttachmentPurpose> purposes) {
		return attachments.stream()
			.filter(attachment -> purposes.contains(attachment.getPurpose()))
			.map(attachment -> fileRef(attachment.getFileId(), files.get(attachment.getFileId())))
			.toList();
	}

	static FileRefResponse fileRef(UUID fileId, StoredFileView file) {
		if (file == null) {
			return new FileRefResponse(fileId, MISSING_FILE, 0, "application/octet-stream");
		}
		return new FileRefResponse(fileId, file.name() == null ? MISSING_FILE : file.name(), file.size(),
			file.contentType());
	}

}
