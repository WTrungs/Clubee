package com.clubee.server.modules.attendance.service;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

enum AttendanceExportFilter {

	PRESENT("Có mặt (gồm đi muộn)", "-co-mat", Set.of("PRESENT", "LATE")),
	ABSENT("Vắng (có phép và không phép)", "-vang", Set.of("EXCUSED", "ABSENT")),
	ALL("Tất cả", "", Set.of("PRESENT", "LATE", "EXCUSED", "ABSENT", AttendanceExportRow.UNMARKED));

	private final String label;

	private final String fileSuffix;

	private final Set<String> statuses;

	AttendanceExportFilter(String label, String fileSuffix, Set<String> statuses) {
		this.label = label;
		this.fileSuffix = fileSuffix;
		this.statuses = statuses;
	}

	String label() {
		return label;
	}

	String fileSuffix() {
		return fileSuffix;
	}

	boolean keeps(AttendanceExportRow row) {
		return statuses.contains(row.status());
	}

	static Optional<AttendanceExportFilter> parse(String value) {
		return Arrays.stream(values()).filter(filter -> filter.name().equals(value)).findFirst();
	}

}
