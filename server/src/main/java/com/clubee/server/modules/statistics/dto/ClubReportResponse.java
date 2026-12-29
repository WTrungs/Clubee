package com.clubee.server.modules.statistics.dto;

import com.clubee.server.modules.asset.api.AssetTotals;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.event.api.EventStatusCount;
import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.member.api.MembershipCounts;
import com.clubee.server.modules.report.api.ReportRange;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ClubReportResponse(ClubRefResponse club, ReportRange range, MembershipCounts members,
	Attendance attendance, Events events, ClubFinanceTotals finance, AssetTotals assets) {

	public record Attendance(AttendanceTally overall, List<SessionRow> sessions) {
	}

	public record SessionRow(UUID sessionId, String title, LocalDate date, String departmentName, boolean closed,
		AttendanceTally tally) {
	}

	public record Events(long total, List<EventStatusCount> byStatus) {
	}

}
