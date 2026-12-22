package com.clubee.server.modules.statistics.service;

import static com.clubee.server.modules.statistics.service.ReportSheets.row;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.modules.statistics.dto.EventReportResponse;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class EventReportDocument {

	private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
		.withZone(ClockConfig.ZONE);

	private EventReportDocument() {
	}

	static ExportDocument of(EventReportResponse report, String title, String eventName, Instant now) {
		List<ExportSheet> sheets = new ArrayList<>(List.of(overview(report), attendance(report), tasks(report)));
		if (report.staff() != null) {
			sheets.add(staff(report.staff()));
		}
		return new ExportDocument(title, "Xuất lúc " + MOMENT.format(now),
			ReportSheets.fileBase("bao-cao-su-kien-", eventName, "su-kien"), sheets);
	}

	private static ExportSheet overview(EventReportResponse report) {
		EventReportResponse.Registrations registrations = report.registrations();
		EventReportResponse.TaskCounts tasks = report.tasks().total();
		Object capacity = registrations.capacity() == null ? "Không giới hạn" : registrations.capacity();
		List<List<Object>> rows = new ArrayList<>(List.of(row("Số chỗ", capacity),
			row("Nhận chỗ", registrations.confirmed()), row("Danh sách chờ", registrations.waitlisted()),
			row("Chờ xác nhận lại", registrations.reconfirmPending()), row("Đã hủy", registrations.cancelled()),
			row("Khách mời", registrations.guests()), row("Khách mời đã có mặt", registrations.guestsCheckedIn()),
			row("Việc của BTC", tasks.total()), row("Việc xong", tasks.done()),
			row("Việc quá hạn", tasks.overdue())));
		if (report.fund() != null) {
			rows.add(row("Số dư quỹ", report.fund().balance()));
			rows.add(row("Thu của quỹ", report.fund().income()));
			rows.add(row("Chi của quỹ", report.fund().expense()));
		}
		return ReportSheets.overview(rows);
	}

	private static ExportSheet attendance(EventReportResponse report) {
		return new ExportSheet("Điểm danh", ReportSheets.withAttendanceColumns("Ngày", "Đã chốt", "Đối tượng"),
			report.attendance().stream()
				.map(day -> ReportSheets.withAttendance(day.tally(), day.day().format(ReportSheets.DAY),
					ReportSheets.yesNo(day.closed()), day.expected()))
				.toList());
	}

	private static ExportSheet tasks(EventReportResponse report) {
		return new ExportSheet("Việc theo tiểu ban",
			List.of("Tiểu ban", "Tổng", "Mới giao", "Đang làm", "Chờ nghiệm thu", "Hoàn thành", "Quá hạn"),
			report.tasks().subcommittees().stream()
				.map(item -> row(item.name(), item.counts().total(), item.counts().assigned(),
					item.counts().inProgress(), item.counts().pendingReview(), item.counts().done(),
					item.counts().overdue()))
				.toList());
	}

	private static ExportSheet staff(List<EventReportResponse.StaffRow> staff) {
		return new ExportSheet("Nhân sự BTC",
			List.of("Họ tên", "Tiểu ban", "Đang làm", "Hoàn thành", "Quá hạn", "Ngày có mặt"), staff.stream()
				.map(item -> row(item.person().fullName(), item.subcommitteeName(), item.open(), item.done(),
					item.overdue(), item.presentDays() + "/" + item.days()))
				.toList());
	}

}
