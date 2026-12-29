package com.clubee.server.modules.statistics.service;

import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.report.api.ReportRange;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class ReportSheets {

	static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final List<String> ATTENDANCE_COLUMNS = List.of("Có mặt", "Đi muộn", "Có phép", "Vắng",
		"Tỉ lệ chuyên cần");

	private static final String NO_RATE = "—";

	private ReportSheets() {
	}

	static ExportSheet overview(List<List<Object>> rows) {
		return new ExportSheet("Tổng quan", List.of("Chỉ số", "Giá trị"), rows);
	}

	static List<Object> row(Object... cells) {
		return Arrays.asList(cells);
	}

	static List<String> withAttendanceColumns(String... columns) {
		List<String> all = new ArrayList<>(List.of(columns));
		all.addAll(ATTENDANCE_COLUMNS);
		return all;
	}

	static List<Object> withAttendance(AttendanceTally tally, Object... cells) {
		List<Object> all = new ArrayList<>(Arrays.asList(cells));
		all.addAll(List.of(tally.present(), tally.late(), tally.excused(), tally.absent(), rate(tally)));
		return all;
	}

	static String rate(AttendanceTally tally) {
		return tally.rate() == null ? NO_RATE : Math.round(tally.rate() * 100) + "%";
	}

	static String yesNo(boolean closed) {
		return closed ? "Có" : "Chưa";
	}

	static String period(ReportRange range) {
		return range.label() + " (" + range.from().format(DAY) + " – " + range.to().format(DAY) + ")";
	}

	static String fileBase(String prefix, String name, String fallback) {
		String slug = SearchText.slug(name);
		return prefix + (slug.isEmpty() ? fallback : slug);
	}

}
