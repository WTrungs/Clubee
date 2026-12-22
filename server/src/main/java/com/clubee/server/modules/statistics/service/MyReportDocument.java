package com.clubee.server.modules.statistics.service;

import static com.clubee.server.modules.statistics.service.ReportSheets.row;

import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.task.api.TaskTally;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class MyReportDocument {

	private MyReportDocument() {
	}

	static ExportDocument of(MyReport report, String fullName) {
		String clubName = report.club().name();
		return new ExportDocument("Báo cáo cá nhân - " + fullName,
			clubName + " - kỳ " + ReportSheets.period(report.range()),
			ReportSheets.fileBase("bao-cao-ca-nhan-", clubName, "clb"), List.of(overview(report), dues(report)));
	}

	private static ExportSheet overview(MyReport report) {
		AttendanceTally attendance = report.attendance();
		TaskTally tasks = report.tasks();
		List<List<Object>> rows = new ArrayList<>(List.of(row("Có mặt", attendance.present()),
			row("Đi muộn", attendance.late()), row("Vắng có phép", attendance.excused()),
			row("Vắng không phép", attendance.absent()), row("Tỉ lệ chuyên cần", ReportSheets.rate(attendance)),
			row("Việc xong đúng hạn", tasks.doneOnTime()), row("Việc xong trễ", tasks.doneLate()),
			row("Việc đang làm", tasks.open()), row("Việc quá hạn", tasks.overdue()),
			row("Điểm đóng góp trong kỳ", report.contribution().total())));
		report.contribution().bySource()
			.forEach(source -> rows.add(row("Điểm từ " + source.label().toLowerCase(Locale.ROOT), source.points())));
		return ReportSheets.overview(rows);
	}

	private static ExportSheet dues(MyReport report) {
		return new ExportSheet("Đóng quỹ", List.of("Đợt", "Hạn nộp", "Phải nộp", "Đã nộp"), report.dues().stream()
			.map(dues -> row(dues.name(), dues.dueOn().format(ReportSheets.DAY), dues.amountDue(), dues.paid()))
			.toList());
	}

}
