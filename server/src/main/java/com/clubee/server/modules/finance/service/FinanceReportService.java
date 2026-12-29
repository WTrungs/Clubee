package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.dto.FinanceReportResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.UnpaidDuesRowResponse;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.api.ReportRange;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FinanceReportService {

	static final int UNPAID_PAGE_SIZE = 20;

	private static final Set<FinanceCategory> REPORT_CATEGORIES = EnumSet.complementOf(
		EnumSet.of(FinanceCategory.FUND_TRANSFER));

	private final FinanceGate gate;

	private final ReportPeriodApi periodApi;

	private final FinanceTransactionRepository transactionRepository;

	private final FundRepository fundRepository;

	private final AdvanceRepository advanceRepository;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final FinanceViews views;

	private final FundEvents fundEvents;

	private final ReportExporter exporter;

	private final AuditTrail auditTrail;

	private final Clock clock;

	@Transactional(readOnly = true)
	public ReportPeriods periods(UUID clubId, UUID accountId) {
		enter(clubId, accountId);
		return periodApi.periods(clubId);
	}

	@Transactional(readOnly = true)
	public FinanceReportResponse report(UUID clubId, UUID accountId, ReportQuery query) {
		enter(clubId, accountId);
		return build(clubId, query);
	}

	@Transactional
	public ExportedFile export(UUID clubId, UUID accountId, String format, ReportQuery query) {
		FinanceViewer viewer = enter(clubId, accountId);
		Optional<ExportFormat> exportFormat = ExportFormat.parse(format);
		new FieldErrors().addIf(exportFormat.isEmpty(), "format", "validation.export.format").throwIfAny();
		FinanceReportResponse report = build(clubId, query);
		List<UnpaidDuesRowResponse> unpaid = unpaidRows(campaignsOf(clubId), null);
		ExportedFile file = exporter.export(FinanceReportDocument.of(report, viewer.club().name(), unpaid),
			exportFormat.orElseThrow(), LocalDate.now(clock));
		auditTrail.recordExport(accountId, clubId, FinanceReportDocument.REPORT_NAME, exportFormat.orElseThrow(),
			unpaid.size() + report.flagged().size());
		return file;
	}

	private FinanceReportResponse build(UUID clubId, ReportQuery query) {
		LocalDate today = LocalDate.now(clock);
		FieldErrors errors = new FieldErrors();
		Optional<ReportRange> range = periodApi.resolve(clubId,
			new ReportPeriodQuery(query.period(), query.key(), query.from(), query.to()), errors);
		Optional<FinanceCategory> category = Inputs.enumOf(FinanceCategory.class, query.category())
			.filter(REPORT_CATEGORIES::contains);
		errors.addIf(present(query.category()) && category.isEmpty(), "category",
			"validation.finance.report.category");
		Optional<Fund> eventFund = Inputs.uuid(query.eventId())
			.flatMap(fundRepository::findByEventId)
			.filter(fund -> fund.getClubId().equals(clubId));
		FundEvent event = eventFund.flatMap(fundEvents::eventOf).orElse(null);
		errors.addIf(present(query.eventId()) && event == null, "eventId", "validation.finance.report.eventId");
		errors.throwIfAny();
		ReportRange period = range.orElseThrow();
		List<FinanceTransaction> rows = transactionRepository.findReportable(clubId, period.from(), period.to())
			.stream()
			.filter(row -> category.isEmpty() || row.getCategory() == category.get())
			.filter(row -> eventFund.isEmpty() || row.getFundId().equals(eventFund.get().getId()))
			.toList();
		long totalIncome = sum(rows, Flow.IN);
		long totalExpense = sum(rows, Flow.OUT);
		Map<UUID, Fund> funds = fundsOf(rows);
		Map<UUID, String> fundNames = fundEvents.namesOf(funds.values());
		long overdueAdvances = advanceRepository.countByClubIdAndStatusInAndSettleByBefore(clubId,
			AdvanceStatus.HELD, today);
		long unpaidMembers = itemRepository.countOwingMembers(campaignRepository.findByClubId(clubId).stream()
			.map(DuesCampaign::getId)
			.toList());
		return new FinanceReportResponse(period.from(), period.to(), period.label(), category.orElse(null),
			event == null ? null : new FinanceReportResponse.EventRef(event.id(), event.name()), totalIncome,
			totalExpense, totalIncome - totalExpense, byCategory(rows), byFund(rows, funds, fundNames),
			byMonth(rows, period), overdueAdvances, unpaidMembers, flagged(rows, fundNames));
	}

	@Transactional(readOnly = true)
	public PageResponse<UnpaidDuesRowResponse> unpaidDues(UUID clubId, UUID accountId, String campaignId, int page,
		int size) {
		enter(clubId, accountId);
		Map<UUID, DuesCampaign> campaigns = campaignsOf(clubId);
		Optional<UUID> only = Optional.empty();
		if (present(campaignId)) {
			only = Inputs.uuid(campaignId).filter(campaigns::containsKey);
			new FieldErrors().addIf(only.isEmpty(), "campaignId", "validation.finance.report.campaignId").throwIfAny();
		}
		List<UnpaidDuesRowResponse> rows = unpaidRows(campaigns, only.orElse(null));
		return Pages.slice(rows, page, size, UNPAID_PAGE_SIZE, Function.identity());
	}

	private Map<UUID, DuesCampaign> campaignsOf(UUID clubId) {
		return campaignRepository.findByClubId(clubId).stream()
			.collect(Collectors.toMap(DuesCampaign::getId, Function.identity()));
	}

	private List<UnpaidDuesRowResponse> unpaidRows(Map<UUID, DuesCampaign> campaigns, UUID onlyCampaign) {
		LocalDate today = LocalDate.now(clock);
		Collator collator = DuesService.nameOrder();
		return itemRepository
			.findOwing(onlyCampaign == null ? campaigns.keySet() : List.of(onlyCampaign)).stream()
			.map(item -> {
				DuesCampaign campaign = campaigns.get(item.getCampaignId());
				return new UnpaidDuesRowResponse(item.getId(), campaign.getId(), campaign.getName(),
					new PersonRefResponse(item.getAccountId(), item.getMemberName()), item.owed(), campaign.getDueOn(),
					campaign.getDueOn().isBefore(today));
			})
			.sorted(Comparator.comparing(UnpaidDuesRowResponse::dueOn)
				.thenComparing(row -> row.member().fullName(), collator)
				.thenComparing(UnpaidDuesRowResponse::campaignName, collator)
				.thenComparing(UnpaidDuesRowResponse::itemId))
			.toList();
	}

	private FinanceViewer enter(UUID clubId, UUID accountId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		if (!viewer.has(Permission.FIN_13)) {
			FinanceGate.forbid("error.finance.forbidden.viewReport");
		}
		return viewer;
	}

	private static List<FinanceReportResponse.CategoryRow> byCategory(List<FinanceTransaction> rows) {
		return rows.stream()
			.collect(Collectors.groupingBy(FinanceTransaction::getCategory))
			.entrySet().stream()
			.map(entry -> new FinanceReportResponse.CategoryRow(entry.getKey(), sum(entry.getValue(), Flow.IN),
				sum(entry.getValue(), Flow.OUT)))
			.sorted(Comparator.comparingLong((FinanceReportResponse.CategoryRow row) -> row.income() + row.expense())
				.reversed()
				.thenComparing(FinanceReportResponse.CategoryRow::category))
			.toList();
	}

	private static List<FinanceReportResponse.FundRow> byFund(List<FinanceTransaction> rows, Map<UUID, Fund> funds,
		Map<UUID, String> fundNames) {
		Collator collator = DuesService.nameOrder();
		return rows.stream()
			.collect(Collectors.groupingBy(FinanceTransaction::getFundId))
			.entrySet().stream()
			.filter(entry -> funds.containsKey(entry.getKey()))
			.map(entry -> {
				Fund fund = funds.get(entry.getKey());
				return new FinanceReportResponse.FundRow(fund.getId(), fundNames.get(fund.getId()),
					fund.isGeneral() ? null : fund.getEventId(), sum(entry.getValue(), Flow.IN),
					sum(entry.getValue(), Flow.OUT));
			})
			.sorted(Comparator.comparing((FinanceReportResponse.FundRow row) -> row.eventId() != null)
				.thenComparing(FinanceReportResponse.FundRow::fundName, collator))
			.toList();
	}

	private static List<FinanceReportResponse.MonthRow> byMonth(List<FinanceTransaction> rows, ReportRange period) {
		Map<YearMonth, List<FinanceTransaction>> grouped = rows.stream()
			.collect(Collectors.groupingBy(row -> YearMonth.from(row.getOccurredOn())));
		List<FinanceReportResponse.MonthRow> months = new ArrayList<>();
		for (YearMonth month = YearMonth.from(period.from()); !month.isAfter(YearMonth.from(period.to()));
			month = month.plusMonths(1)) {
			List<FinanceTransaction> list = grouped.getOrDefault(month, List.of());
			months.add(new FinanceReportResponse.MonthRow(month.toString(), sum(list, Flow.IN), sum(list, Flow.OUT)));
		}
		return months;
	}

	private List<FinanceReportResponse.FlaggedRow> flagged(List<FinanceTransaction> rows, Map<UUID, String> fundNames) {
		List<FinanceTransaction> selfChecked = rows.stream()
			.filter(row -> row.getType() == TransactionType.EXPENSE && row.getApproverId() != null
				&& row.getApproverId().equals(row.getPosterId()))
			.sorted(Comparator.comparing(FinanceTransaction::getOccurredOn).thenComparing(FinanceTransaction::getSortAt))
			.toList();
		Map<UUID, PersonRefResponse> people = views.people(
			selfChecked.stream().map(FinanceTransaction::getApproverId).toList());
		return selfChecked.stream()
			.map(row -> new FinanceReportResponse.FlaggedRow(row.getId(), row.getDescription(), row.getAmount(),
				row.getOccurredOn(), fundNames.getOrDefault(row.getFundId(), ""), people.get(row.getApproverId())))
			.toList();
	}

	private Map<UUID, Fund> fundsOf(List<FinanceTransaction> rows) {
		if (rows.isEmpty()) {
			return Map.of();
		}
		return fundRepository.findByIdIn(rows.stream().map(FinanceTransaction::getFundId).collect(Collectors.toSet()))
			.stream()
			.collect(Collectors.toMap(Fund::getId, Function.identity()));
	}

	private static long sum(List<FinanceTransaction> rows, Flow direction) {
		return rows.stream()
			.filter(row -> row.getDirection() == direction)
			.mapToLong(FinanceTransaction::getAmount)
			.sum();
	}

	private static boolean present(String value) {
		return value != null && !value.isBlank();
	}

}
