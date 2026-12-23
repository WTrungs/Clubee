package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.finance.dto.CreateTransactionRequest;
import com.clubee.server.modules.finance.dto.TransactionDetailResponse;
import com.clubee.server.modules.finance.dto.TransactionSummaryResponse;
import com.clubee.server.modules.finance.entity.AttachmentPurpose;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransactionService {

	static final int DEFAULT_PAGE_SIZE = 20;

	private static final Sort LEDGER_ORDER = Sort.by(Sort.Order.desc("sortDate"), Sort.Order.desc("sortAt"),
		Sort.Order.desc("id"));

	private final FinanceGate gate;

	private final GeneralFunds generalFunds;

	private final FundRepository fundRepository;

	private final FinanceTransactionRepository transactionRepository;

	private final Vouchers vouchers;

	private final FinanceViews views;

	private final AccountDirectory accountDirectory;

	private final FinanceAudit financeAudit;

	private final FinanceNotices notices;

	private final FundEvents fundEvents;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<TransactionSummaryResponse> list(UUID clubId, UUID accountId, TransactionFilter filter,
		int page, int size) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		generalFunds.ensure(clubId);
		UUID fundId = null;
		if (filter.fundId() != null) {
			Fund fund = Inputs.uuid(filter.fundId())
				.flatMap(id -> fundRepository.findByIdAndClubId(id, clubId))
				.orElseThrow(() -> new BusinessException(ErrorCode.FUND_NOT_FOUND));
			if (!viewer.canViewFund(fund)) {
				FinanceGate.forbidFund(fund);
			}
			fundId = fund.getId();
		}
		String keyword = SearchText.normalize(filter.q());
		Set<UUID> namedProposers = keyword.isEmpty() ? Set.of() : proposersNamed(clubId, keyword);
		Optional<Specification<FinanceTransaction>> specification = specificationOf(viewer,
			fundRepository.findByClubId(clubId), fundId, filter, keyword, namedProposers);
		PageRequest pageRequest = Pages.request(page, size, LEDGER_ORDER);
		if (specification.isEmpty()) {
			return new PageResponse<>(List.of(), pageRequest.getPageNumber(), pageRequest.getPageSize(), 0, 0);
		}
		Page<FinanceTransaction> rows = transactionRepository.findAll(specification.get(), pageRequest);
		List<TransactionSummaryResponse> content = views.summaries(viewer, rows.getContent(), fundId);
		return new PageResponse<>(content, rows.getNumber(), rows.getSize(), rows.getTotalElements(),
			rows.getTotalPages());
	}

	@Transactional(readOnly = true)
	public TransactionDetailResponse get(UUID clubId, UUID transactionId, UUID accountId, String perspectiveFundId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		FinanceTransaction transaction = visibleTransaction(viewer, transactionId);
		return views.detail(viewer, transaction, Inputs.uuid(perspectiveFundId).orElse(null));
	}

	@Transactional
	public TransactionDetailResponse create(UUID clubId, UUID accountId, CreateTransactionRequest request) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		Fund general = generalFunds.ensure(clubId);
		Fund fund = Inputs.uuid(request.fundId())
			.flatMap(id -> id.equals(general.getId()) ? Optional.of(general)
				: fundRepository.lockByIdAndClubId(id, clubId))
			.orElseThrow(() -> new BusinessException(ErrorCode.FUND_NOT_FOUND));
		Optional<TransactionType> type = Inputs.enumOf(TransactionType.class, request.type())
			.filter(candidate -> candidate != TransactionType.TRANSFER);
		if (type.isEmpty()) {
			new FieldErrors().add("type", "validation.finance.type.invalid").throwIfAny();
		}
		FinanceTransaction created = switch (type.orElseThrow()) {
			case INCOME -> recordIncome(viewer, fund, request);
			case EXPENSE -> proposeExpense(viewer, fund, request);
			default -> createAdjustment(viewer, fund, request);
		};
		financeAudit.created(created, fund, accountId);
		return views.detail(viewer, created, null);
	}

	FinanceTransaction visibleTransaction(FinanceViewer viewer, UUID transactionId) {
		FinanceTransaction transaction = transactionRepository.findByIdAndClubId(transactionId, viewer.clubId())
			.orElseThrow(() -> new BusinessException(ErrorCode.TRANSACTION_NOT_FOUND));
		Fund fund = fundRepository.findByIdAndClubId(transaction.getFundId(), viewer.clubId()).orElseThrow();
		Fund target = transaction.getTargetFundId() == null ? null
			: fundRepository.findByIdAndClubId(transaction.getTargetFundId(), viewer.clubId()).orElse(null);
		if (!viewer.canViewTransaction(transaction, fund, target)) {
			if (transaction.isPosted()) {
				FinanceGate.forbidFund(fund);
			}
			FinanceGate.forbid("error.finance.forbidden.viewPending");
		}
		return transaction;
	}

	private FinanceTransaction recordIncome(FinanceViewer viewer, Fund fund, CreateTransactionRequest request) {
		if (!viewer.has(Permission.FIN_02)) {
			FinanceGate.forbid("error.finance.forbidden.recordIncome");
		}
		requireOpen(fund);
		FieldErrors errors = new FieldErrors();
		List<FinanceAttachment> attachments = commonChecks(viewer, request, errors);
		Optional<FinanceCategory> category = Inputs.enumOf(FinanceCategory.class, request.category())
			.filter(FinanceCategory.INCOME::contains);
		errors.addIf(category.isEmpty(), "category", "validation.finance.category.income");
		LocalDate today = LocalDate.now(clock);
		Optional<LocalDate> occurredOn = Inputs.date(request.occurredOn()).filter(date -> !date.isAfter(today));
		errors.addIf(occurredOn.isEmpty(), "occurredOn", "validation.finance.occurredOn.invalid");
		errors.throwIfAny();
		FinanceTransaction transaction = transactionRepository.saveAndFlush(FinanceTransaction.income(fund,
			request.amount(), category.orElseThrow(), Inputs.trim(request.description()), occurredOn.orElseThrow(),
			viewer.accountId(), Instant.now(clock)));
		vouchers.attachToTransaction(attachments, transaction.getId(), AttachmentPurpose.CREATION);
		return transaction;
	}

	private FinanceTransaction proposeExpense(FinanceViewer viewer, Fund fund, CreateTransactionRequest request) {
		if (!viewer.canPropose(fund, Permission.FIN_01)) {
			FinanceGate.forbid(!fund.isGeneral() && viewer.leadPermissions().contains(Permission.FIN_01)
				? "error.finance.forbidden.proposeEventExpense" : "error.finance.forbidden.proposeExpense");
		}
		requireOpen(fund);
		FieldErrors errors = new FieldErrors();
		List<FinanceAttachment> attachments = commonChecks(viewer, request, errors);
		Optional<FinanceCategory> category = Inputs.enumOf(FinanceCategory.class, request.category())
			.filter(FinanceCategory.EXPENSE::contains);
		errors.addIf(category.isEmpty(), "category", "validation.finance.category.expense");
		errors.throwIfAny();
		if (category.orElseThrow() != FinanceCategory.REFUND && fundEvents.refundOnly(fund)) {
			throw new BusinessException(ErrorCode.EVENT_CANCELLED);
		}
		FinanceTransaction transaction = transactionRepository.saveAndFlush(FinanceTransaction.expenseProposal(fund,
			request.amount(), category.orElseThrow(), Inputs.trim(request.description()), viewer.accountId(),
			LocalDate.now(clock), Instant.now(clock)));
		vouchers.attachToTransaction(attachments, transaction.getId(), AttachmentPurpose.CREATION);
		notices.expenseProposed(transaction, fund, viewer.accountId());
		return transaction;
	}

	private FinanceTransaction createAdjustment(FinanceViewer viewer, Fund fund, CreateTransactionRequest request) {
		if (!viewer.has(Permission.FIN_05)) {
			FinanceGate.forbid("error.finance.forbidden.adjust");
		}
		requireOpen(fund);
		FinanceTransaction original = Inputs.uuid(request.originalTransactionId())
			.flatMap(id -> transactionRepository.findByIdAndClubId(id, viewer.clubId()))
			.filter(candidate -> candidate.getFundId().equals(fund.getId()))
			.filter(candidate -> FinanceActions.adjustable(candidate, fund))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ORIGINAL));
		FieldErrors errors = new FieldErrors();
		errors.addIf(!Inputs.validAmount(request.amount()), "amount", "validation.finance.amount.range");
		List<FinanceAttachment> attachments = vouchers.resolve(request.attachmentIds(), viewer, 0, "attachmentIds",
			errors);
		String reason = Inputs.trim(request.description());
		errors.addIf(!Inputs.lengthBetween(reason, 5, 200), "description", "validation.finance.adjustReason.size");
		Optional<Flow> direction = Inputs.enumOf(Flow.class, request.direction());
		errors.addIf(direction.isEmpty(), "direction", "validation.finance.direction.invalid");
		errors.throwIfAny();
		FinanceTransaction transaction = transactionRepository.saveAndFlush(FinanceTransaction.adjustment(fund,
			original, direction.orElseThrow(), request.amount(), reason, viewer.accountId(), LocalDate.now(clock),
			Instant.now(clock)));
		vouchers.attachToTransaction(attachments, transaction.getId(), AttachmentPurpose.CREATION);
		if (transaction.isAdjustmentDecrease()) {
			notices.decreaseProposed(transaction, original, fund, viewer.accountId());
		}
		return transaction;
	}

	private List<FinanceAttachment> commonChecks(FinanceViewer viewer, CreateTransactionRequest request,
		FieldErrors errors) {
		errors.addIf(!Inputs.validAmount(request.amount()), "amount", "validation.finance.amount.range");
		errors.addIf(!Inputs.lengthBetween(Inputs.trim(request.description()), 3, 200), "description",
			"validation.finance.description.size");
		return vouchers.resolve(request.attachmentIds(), viewer, 0, "attachmentIds", errors);
	}

	private static void requireOpen(Fund fund) {
		if (!fund.isOpen()) {
			throw new BusinessException(ErrorCode.FUND_SETTLED);
		}
	}

	private Set<UUID> proposersNamed(UUID clubId, String keyword) {
		return accountDirectory.namesOf(transactionRepository.findProposerIdsByClubId(clubId)).values().stream()
			.filter(name -> SearchText.normalize(name.fullName()).contains(keyword))
			.map(PersonName::id)
			.collect(Collectors.toSet());
	}

	private static Optional<Specification<FinanceTransaction>> specificationOf(FinanceViewer viewer, List<Fund> funds,
		UUID fundId, TransactionFilter filter, String keyword, Set<UUID> namedProposers) {
		List<TransactionStatus> statuses = parsed(TransactionStatus.class, filter.statuses());
		List<TransactionType> types = parsed(TransactionType.class, filter.types());
		Optional<FinanceCategory> category = Inputs.enumOf(FinanceCategory.class, filter.category());
		if (statuses == null || types == null || (filter.category() != null && category.isEmpty())) {
			return Optional.empty();
		}
		LocalDate from = Inputs.date(filter.from()).orElse(null);
		LocalDate to = Inputs.date(filter.to()).orElse(null);
		Set<UUID> readable = idsOf(funds, viewer::canViewFund);
		Set<UUID> reviewable = idsOf(funds, viewer::canViewRequests);
		UUID me = viewer.accountId();
		return Optional.of((root, query, builder) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(builder.equal(root.get("clubId"), viewer.clubId()));
			if (fundId != null) {
				predicates.add(builder.or(builder.equal(root.get("fundId"), fundId),
					builder.equal(root.get("targetFundId"), fundId)));
			}
			if (!statuses.isEmpty()) {
				predicates.add(root.get("status").in(statuses));
			}
			if (!types.isEmpty()) {
				predicates.add(root.get("type").in(types));
			}
			category.ifPresent(value -> predicates.add(builder.equal(root.get("category"), value)));
			if (from != null) {
				predicates.add(builder.greaterThanOrEqualTo(root.get("occurredOn"), from));
			}
			if (to != null) {
				predicates.add(builder.lessThanOrEqualTo(root.get("occurredOn"), to));
			}
			if (filter.mine()) {
				predicates.add(builder.equal(root.get("proposerId"), me));
			}
			if (!keyword.isEmpty()) {
				Predicate described = builder.like(root.get("searchText"), "%" + escape(keyword) + "%", '\\');
				predicates.add(namedProposers.isEmpty() ? described
					: builder.or(described, root.get("proposerId").in(namedProposers)));
			}
			if (!viewer.has(Permission.FIN_15)) {
				Predicate ledger = builder.and(builder.equal(root.get("status"), TransactionStatus.POSTED),
					builder.or(within(builder, root.get("fundId"), readable),
						within(builder, root.get("targetFundId"), readable)));
				Predicate own = viewer.member() ? builder.equal(root.get("proposerId"), me) : builder.disjunction();
				Predicate requests = builder.and(builder.notEqual(root.get("status"), TransactionStatus.POSTED),
					builder.or(within(builder, root.get("fundId"), reviewable), own));
				predicates.add(builder.or(ledger, requests));
			}
			return builder.and(predicates.toArray(Predicate[]::new));
		});
	}

	private static Set<UUID> idsOf(List<Fund> funds, java.util.function.Predicate<Fund> allowed) {
		return funds.stream().filter(allowed).map(Fund::getId).collect(Collectors.toSet());
	}

	private static Predicate within(CriteriaBuilder builder, Expression<UUID> column, Set<UUID> ids) {
		return ids.isEmpty() ? builder.disjunction() : column.in(ids);
	}

	private static <E extends Enum<E>> List<E> parsed(Class<E> type, List<String> values) {
		if (values == null || values.isEmpty()) {
			return List.of();
		}
		List<E> result = values.stream()
			.map(value -> Inputs.enumOf(type, value).orElse(null))
			.filter(Objects::nonNull)
			.toList();
		return result.isEmpty() ? null : result;
	}

	private static String escape(String keyword) {
		return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
