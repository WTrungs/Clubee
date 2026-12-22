package com.clubee.server.modules.finance.service;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.finance.dto.FinanceReportResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.ReportPeriodOptionResponse;
import com.clubee.server.modules.finance.dto.ReportPeriodsResponse;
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
import com.clubee.server.modules.term.api.TermApi;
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

	static final int CUSTOM_MAX_YEARS = 5;

	static final int UNPAID_PAGE_SIZE = 20;

	static final String CUSTOM = "CUSTOM";

	private static final Set<FinanceCategory> REPORT_CATEGORIES = EnumSet.complementOf(
		EnumSet.of(FinanceCategory.FUND_TRANSFER));

	private final FinanceGate gate;

	private final ClubQuery clubQuery;

	private final TermApi termApi;

	private final FinanceTransactionRepository transactionRepository;

	private final FundRepository fundRepository;

	private final AdvanceRepository advanceRepository;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final FinanceViews views;

	private final Clock clock;

	@Transactional(readOnly = true)
	public ReportPeriodsResponse periods(UUID clubId, UUID accountId) {
		return periodsOf(enter(clubId, accountId), LocalDate.now(clock));
	}

	@Transactional(readOnly = true)
	public FinanceReportResponse report(UUID clubId, UUID accountId, ReportQuery query) {
		FinanceViewer viewer = enter(clubId, accountId);
		LocalDate today = LocalDate.now(clock);
		FieldErrors errors = new FieldErrors();
		Optional<Range> range = rangeOf(viewer, query, today, errors);
		Optional<FinanceCategory> category = Inputs.enumOf(FinanceCategory.class, query.category())
			.filter(REPORT_CATEGORIES::contains);
		errors.addIf(present(query.category()) && category.isEmpty(), "category",
			"validation.finance.report.category");
		errors.addIf(present(query.eventId()), "eventId", "validation.finance.report.eventId");
		errors.throwIfAny();
		Range period = range.orElseThrow();
		List<FinanceTransaction> rows = transactionRepository.findReportable(clubId, period.from(), period.to())
			.stream()
			.filter(row -> category.isEmpty() || row.getCategory() == category.get())
			.toList();
		long totalIncome = sum(rows, Flow.IN);
		long totalExpense = sum(rows, Flow.OUT);
		Map<UUID, Fund> funds = fundsOf(rows);
		long overdueAdvances = advanceRepository.countByClubIdAndStatusInAndSettleByBefore(clubId,
			AdvanceStatus.HELD, today);
		long unpaidMembers = itemRepository.countOwingMembers(campaignRepository.findByClubId(clubId).stream()
			.map(DuesCampaign::getId)
			.toList());
		return new FinanceReportResponse(period.from(), period.to(), period.label(), category.orElse(null), null,
			totalIncome, totalExpense, totalIncome - totalExpense, byCategory(rows), byFund(rows, funds),
			byMonth(rows, period), overdueAdvances, unpaidMembers, flagged(rows, funds));
	}

	@Transactional(readOnly = true)
	public PageResponse<UnpaidDuesRowResponse> unpaidDues(UUID clubId, UUID accountId, String campaignId, int page,
		int size) {
		enter(clubId, accountId);
		Map<UUID, DuesCampaign> campaigns = campaignRepository.findByClubId(clubId).stream()
			.collect(Collectors.toMap(DuesCampaign::getId, Function.identity()));
		Optional<UUID> only = Optional.empty();
		if (present(campaignId)) {
			only = Inputs.uuid(campaignId).filter(campaigns::containsKey);
			new FieldErrors().addIf(only.isEmpty(), "campaignId", "validation.finance.report.campaignId").throwIfAny();
		}
		UUID onlyCampaign = only.orElse(null);
		LocalDate today = LocalDate.now(clock);
		Collator collator = DuesService.nameOrder();
		List<UnpaidDuesRowResponse> rows = itemRepository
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
		return Pages.slice(rows, page, size, UNPAID_PAGE_SIZE, Function.identity());
	}

	private FinanceViewer enter(UUID clubId, UUID accountId) {
		FinanceViewer viewer = gate.enter(clubId, accountId);
		if (!viewer.has(Permission.FIN_13)) {
			FinanceGate.forbid("error.finance.forbidden.viewReport");
		}
		return viewer;
	}

	private ReportPeriodsResponse periodsOf(FinanceViewer viewer, LocalDate today) {
		return new ReportPeriodsResponse(ReportPeriods.months(today),
			ReportPeriods.semesters(clubQuery.financeSettingsOf(viewer.clubId()), viewer.club().foundedOn(), today),
			ReportPeriods.terms(termApi.listByClub(viewer.clubId()), today));
	}

	private Optional<Range> rangeOf(FinanceViewer viewer, ReportQuery query, LocalDate today, FieldErrors errors) {
		String period = query.period() == null ? "" : query.period();
		if (CUSTOM.equals(period)) {
			Optional<LocalDate> from = Inputs.date(query.from());
			Optional<LocalDate> to = Inputs.date(query.to());
			errors.addIf(from.isEmpty(), "from", "validation.finance.report.from");
			if (to.isEmpty()) {
				errors.add("to", "validation.finance.report.to");
			}
			else if (from.isPresent() && from.get().isAfter(to.get())) {
				errors.add("to", "validation.finance.report.toBeforeFrom");
			}
			else if (from.isPresent() && to.get().isAfter(from.get().plusYears(CUSTOM_MAX_YEARS))) {
				errors.add("to", "validation.finance.report.tooLong");
			}
			if (!errors.isEmpty()) {
				return Optional.empty();
			}
			return Optional.of(new Range(from.orElseThrow(), to.orElseThrow(), "Khoảng ngày tự chọn"));
		}
		if (!List.of(ReportPeriods.MONTH, ReportPeriods.SEMESTER, ReportPeriods.TERM).contains(period)) {
			errors.add("period", "validation.finance.report.period");
			return Optional.empty();
		}
		ReportPeriodsResponse periods = periodsOf(viewer, today);
		List<ReportPeriodOptionResponse> options = switch (period) {
			case ReportPeriods.MONTH -> periods.months();
			case ReportPeriods.SEMESTER -> periods.semesters();
			default -> periods.terms();
		};
		Optional<Range> range = options.stream()
			.filter(option -> option.key().equals(query.key()))
			.findFirst()
			.map(option -> new Range(option.from(), option.to(), option.label()));
		errors.addIf(range.isEmpty(), "key", "validation.finance.report.key");
		return range;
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

	private static List<FinanceReportResponse.FundRow> byFund(List<FinanceTransaction> rows, Map<UUID, Fund> funds) {
		Collator collator = DuesService.nameOrder();
		return rows.stream()
			.collect(Collectors.groupingBy(FinanceTransaction::getFundId))
			.entrySet().stream()
			.filter(entry -> funds.containsKey(entry.getKey()))
			.map(entry -> {
				Fund fund = funds.get(entry.getKey());
				return new FinanceReportResponse.FundRow(fund.getId(), FinanceViews.fundName(fund),
					fund.isGeneral() ? null : fund.getEventId(), sum(entry.getValue(), Flow.IN),
					sum(entry.getValue(), Flow.OUT));
			})
			.sorted(Comparator.comparing((FinanceReportResponse.FundRow row) -> row.eventId() != null)
				.thenComparing(FinanceReportResponse.FundRow::fundName, collator))
			.toList();
	}

	private static List<FinanceReportResponse.MonthRow> byMonth(List<FinanceTransaction> rows, Range period) {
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

	private List<FinanceReportResponse.FlaggedRow> flagged(List<FinanceTransaction> rows, Map<UUID, Fund> funds) {
		List<FinanceTransaction> selfChecked = rows.stream()
			.filter(row -> row.getType() == TransactionType.EXPENSE && row.getApproverId() != null
				&& row.getApproverId().equals(row.getPosterId()))
			.sorted(Comparator.comparing(FinanceTransaction::getOccurredOn).thenComparing(FinanceTransaction::getSortAt))
			.toList();
		Map<UUID, PersonRefResponse> people = views.people(
			selfChecked.stream().map(FinanceTransaction::getApproverId).toList());
		return selfChecked.stream()
			.map(row -> new FinanceReportResponse.FlaggedRow(row.getId(), row.getDescription(), row.getAmount(),
				row.getOccurredOn(), funds.containsKey(row.getFundId()) ? FinanceViews.fundName(funds.get(row.getFundId()))
					: "", people.get(row.getApproverId())))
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

	private record Range(LocalDate from, LocalDate to, String label) {
	}

}
