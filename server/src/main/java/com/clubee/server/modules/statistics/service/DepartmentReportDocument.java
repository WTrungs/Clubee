package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.statistics.dto.DepartmentReportResponse;
import java.util.List;
import java.util.Map;

final class DepartmentReportDocument {

	private static final Map<MemberStatus, String> STATUS_LABELS = Map.of(MemberStatus.PROBATION, "Thử việc",
		MemberStatus.ACTIVE, "Chính thức", MemberStatus.ON_LEAVE, "Tạm nghỉ");

	private DepartmentReportDocument() {
	}

	static ExportDocument of(DepartmentReportResponse report, String title, String clubName) {
		return new ExportDocument(title + " - " + clubName, "Kỳ " + ReportSheets.period(report.range()),
			ReportSheets.fileBase("bao-cao-ban-", report.department().name(), "chuyen-mon"),
			List.of(members(report.rows())));
	}

	private static ExportSheet members(List<DepartmentReportResponse.Row> rows) {
		return new ExportSheet("Thành viên",
			ReportSheets.withAttendanceColumns("Họ tên", "Trạng thái", "Chức vụ", "Xong đúng hạn", "Xong trễ",
				"Đang làm", "Quá hạn"),
			rows.stream()
				.map(row -> ReportSheets.withAttendance(row.attendance(), row.person().fullName(),
					STATUS_LABELS.get(row.status()), row.positionTitle(), row.tasks().doneOnTime(),
					row.tasks().doneLate(), row.tasks().open(), row.tasks().overdue()))
				.toList());
	}

}
