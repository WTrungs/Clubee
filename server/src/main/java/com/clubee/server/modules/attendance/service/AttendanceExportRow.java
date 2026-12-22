package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.attendance.dto.AttendanceRecordDetailResponse;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.event.api.EventGuestSummary;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

record AttendanceExportRow(
		String fullName,
		String departmentName,
		String status,
		Instant recordedAt,
		String method,
		List<String> notes) {

	static final String UNMARKED = "UNMARKED";

	static AttendanceExportRow ofMember(AttendanceRowResponse row) {
		AttendanceRecordDetailResponse record = row.record();
		List<String> notes = new ArrayList<>();
		if (row.extra()) {
			notes.add("Người phát sinh");
		}
		if (row.absenceRequest() != null && "APPROVED".equals(row.absenceRequest().status())) {
			notes.add("Có đơn xin phép đã duyệt");
		}
		if (record != null && !record.changes().isEmpty()) {
			notes.add("Đã sửa sau khi chốt");
		}
		return record == null
			? new AttendanceExportRow(row.person().fullName(), row.departmentName(), UNMARKED, null, null, notes)
			: new AttendanceExportRow(row.person().fullName(), row.departmentName(), record.status(),
				record.recordedAt(), methodOf(record), notes);
	}

	static AttendanceExportRow ofGuest(EventGuestSummary guest, Instant checkedInAt, boolean closed) {
		String missing = closed ? "ABSENT" : UNMARKED;
		return new AttendanceExportRow(
			guest.fullName(),
			null,
			checkedInAt == null ? missing : "PRESENT",
			checkedInAt,
			checkedInAt == null ? null : "Ban tổ chức ghi theo mã tham dự",
			List.of("Khách mời"));
	}

	List<Object> cells(int number) {
		return Arrays.asList(
			number,
			fullName,
			departmentName,
			UNMARKED.equals(status) ? "Chưa điểm danh" : AttendanceStatusText.of(AttendanceStatus.valueOf(status)),
			recordedAt == null ? null : DateText.dateTime(recordedAt),
			method,
			notes.isEmpty() ? null : String.join("; ", notes));
	}

	private static String methodOf(AttendanceRecordDetailResponse record) {
		if ("QR".equals(record.method())) {
			return "Quét mã QR";
		}
		return "Ghi tay bởi " + (record.recordedBy() == null ? "" : record.recordedBy().fullName());
	}

}
