package com.clubee.server.modules.statistics.service;

import com.clubee.server.modules.asset.api.AssetTotals;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.SessionTally;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.event.api.EventStatusCount;
import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.member.api.MembershipCounts;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.statistics.dto.ClubRefResponse;
import com.clubee.server.modules.statistics.dto.ClubReportResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

record ClubReport(ClubSnapshot club, ReportRange range, MembershipCounts members, List<SessionTally> sessions,
	Map<UUID, String> departmentNames, List<EventStatusCount> events, ClubFinanceTotals finance, AssetTotals assets) {

	String departmentNameOf(SessionTally session) {
		return session.departmentId() == null ? null : departmentNames.get(session.departmentId());
	}

	AttendanceTally overallAttendance() {
		return AttendanceTally.sum(sessions.stream().map(SessionTally::tally).toList());
	}

	long eventCount() {
		return events.stream().mapToLong(EventStatusCount::count).sum();
	}

	ClubReportResponse toResponse() {
		return new ClubReportResponse(new ClubRefResponse(club.id(), club.name()), range, members,
			new ClubReportResponse.Attendance(overallAttendance(), sessions.stream()
				.map(row -> new ClubReportResponse.SessionRow(row.sessionId(), row.title(), row.date(),
					departmentNameOf(row), row.closed(), row.tally()))
				.toList()),
			new ClubReportResponse.Events(eventCount(), events), finance, assets);
	}

}
