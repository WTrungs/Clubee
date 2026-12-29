package com.clubee.server.modules.statistics.service;

import static com.clubee.server.modules.statistics.service.ReportSheets.row;

import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.modules.asset.api.AssetTotals;
import java.util.List;
import java.util.Map;

final class ClubReportDocument {

	private static final Map<String, String> EVENT_STATUS_LABELS = Map.of("PENDING_APPROVAL", "Chờ duyệt", "APPROVED",
		"Đã duyệt", "REGISTRATION_OPEN", "Mở đăng ký", "ONGOING", "Đang diễn ra", "ENDED", "Đã kết thúc", "CLOSED",
		"Đã đóng", "CANCELLED", "Đã hủy");

	private ClubReportDocument() {
	}

	static ExportDocument of(ClubReport report) {
		String name = report.club().name();
		return new ExportDocument("Báo cáo CLB " + name, "Kỳ " + ReportSheets.period(report.range()),
			ReportSheets.fileBase("bao-cao-clb-", name, "clb"), List.of(overview(report), sessions(report),
				events(report)));
	}

	private static ExportSheet overview(ClubReport report) {
		AssetTotals assets = report.assets();
		return ReportSheets.overview(List.of(row("Thử việc", report.members().probation()),
			row("Chính thức", report.members().active()), row("Tạm nghỉ", report.members().onLeave()),
			row("Vào trong kỳ", report.members().joined()), row("Rời trong kỳ", report.members().left()),
			row("Chuyên cần chung", ReportSheets.rate(report.overallAttendance())),
			row("Số sự kiện", report.eventCount()), row("Tổng thu", report.finance().income()),
			row("Tổng chi", report.finance().expense()), row("Chênh lệch", report.finance().net()),
			row("Số dư Quỹ chung", report.finance().generalBalance()),
			row("Số dư quỹ sự kiện", report.finance().eventFundsBalance()), row("Số tài sản", assets.assetCount()),
			row("Chiếc tốt, hỏng, mất, đã thanh lý", "%d, %d, %d, %d".formatted(assets.good(), assets.damaged(),
				assets.lost(), assets.disposed())),
			row("Giá trị tài sản còn giữ", assets.heldValue()), row("Chiếc đang cho mượn", assets.onLoan()),
			row("Lượt mượn quá hạn", assets.overdueLoans()), row("Lượt cho mượn trong kỳ", assets.loansInRange()),
			row("Sự cố trong kỳ", assets.incidentsInRange())));
	}

	private static ExportSheet sessions(ClubReport report) {
		return new ExportSheet("Chuyên cần theo buổi",
			ReportSheets.withAttendanceColumns("Buổi", "Ngày", "Ban", "Đã chốt"), report.sessions().stream()
				.map(row -> ReportSheets.withAttendance(row.tally(), row.title(), row.date().format(ReportSheets.DAY),
					row.departmentId() == null ? "Toàn CLB" : report.departmentNameOf(row), ReportSheets.yesNo(row.closed())))
				.toList());
	}

	private static ExportSheet events(ClubReport report) {
		return new ExportSheet("Sự kiện", List.of("Trạng thái", "Số sự kiện"), report.events().stream()
			.map(count -> row(EVENT_STATUS_LABELS.get(count.status()), count.count()))
			.toList());
	}

}
