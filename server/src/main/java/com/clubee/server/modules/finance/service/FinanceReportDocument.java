package com.clubee.server.modules.finance.service;

import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.finance.dto.FinanceReportResponse;
import com.clubee.server.modules.finance.dto.UnpaidDuesRowResponse;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class FinanceReportDocument {

	static final String REPORT_NAME = "Báo cáo thu chi";

	static final Map<FinanceCategory, String> CATEGORY_LABELS = new EnumMap<>(Map.ofEntries(
		Map.entry(FinanceCategory.MEMBER_DUES, "Đóng quỹ thành viên"), Map.entry(FinanceCategory.SPONSORSHIP, "Tài trợ"),
		Map.entry(FinanceCategory.EVENT_REVENUE, "Doanh thu sự kiện"), Map.entry(FinanceCategory.OTHER_INCOME, "Thu khác"),
		Map.entry(FinanceCategory.EQUIPMENT, "Thiết bị, nhạc cụ"), Map.entry(FinanceCategory.VENUE, "Thuê địa điểm"),
		Map.entry(FinanceCategory.PRINTING, "In ấn, truyền thông"), Map.entry(FinanceCategory.FOOD, "Ăn uống"),
		Map.entry(FinanceCategory.TRAVEL, "Di chuyển"), Map.entry(FinanceCategory.OTHER_EXPENSE, "Chi khác"),
		Map.entry(FinanceCategory.REFUND, "Hoàn trả"), Map.entry(FinanceCategory.FUND_TRANSFER, "Chuyển quỹ"),
		Map.entry(FinanceCategory.CO_HOST_SHARE, "Chia CLB đồng tổ chức")));

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private FinanceReportDocument() {
	}

	static ExportDocument of(FinanceReportResponse report, String clubName, List<UnpaidDuesRowResponse> unpaid) {
		List<String> filters = new ArrayList<>();
		if (report.category() != null) {
			filters.add("hạng mục " + CATEGORY_LABELS.get(report.category()));
		}
		if (report.event() != null) {
			filters.add("sự kiện " + report.event().name());
		}
		String subtitle = "Kỳ " + report.label() + " (" + report.from().format(DAY) + " – " + report.to().format(DAY)
			+ ")" + (filters.isEmpty() ? "" : " - " + String.join(", ", filters));
		String slug = SearchText.slug(clubName);
		return new ExportDocument(REPORT_NAME + " " + clubName, subtitle,
			"bao-cao-thu-chi-" + (slug.isEmpty() ? "clb" : slug), List.of(overview(report), sheet("Theo hạng mục",
				List.of("Hạng mục", "Thu", "Chi"), report.byCategory().stream()
					.map(row -> row(CATEGORY_LABELS.get(row.category()), row.income(), row.expense()))
					.toList()),
				sheet("Theo quỹ", List.of("Quỹ", "Thu", "Chi"), report.byFund().stream()
					.map(row -> row(row.fundName(), row.income(), row.expense()))
					.toList()),
				sheet("Theo tháng", List.of("Tháng", "Thu", "Chi"), report.byMonth().stream()
					.map(row -> row(row.month(), row.income(), row.expense()))
					.toList()),
				sheet("Cùng người duyệt và ghi sổ", List.of("Ngày", "Nội dung", "Số tiền", "Quỹ", "Người"),
					report.flagged().stream()
						.map(row -> row(row.occurredOn().format(DAY), row.description(), row.amount(), row.fundName(),
							row.person().fullName()))
						.toList()),
				sheet("Chưa nộp quỹ", List.of("Đợt", "Thành viên", "Còn thiếu", "Hạn", "Quá hạn"), unpaid.stream()
					.map(row -> row(row.campaignName(), row.member().fullName(), row.owed(), row.dueOn().format(DAY),
						row.overdue() ? "Có" : "Không"))
					.toList())));
	}

	private static ExportSheet overview(FinanceReportResponse report) {
		return sheet("Tổng quan", List.of("Chỉ số", "Giá trị"), List.of(row("Tổng thu", report.totalIncome()),
			row("Tổng chi", report.totalExpense()), row("Chênh lệch", report.net()),
			row("Tạm ứng quá hạn", report.overdueAdvanceCount()), row("Người còn thiếu quỹ", report.unpaidDuesCount())));
	}

	private static ExportSheet sheet(String name, List<String> columns, List<List<Object>> rows) {
		return new ExportSheet(name, columns, rows);
	}

	private static List<Object> row(Object... cells) {
		return Arrays.asList(cells);
	}

}
