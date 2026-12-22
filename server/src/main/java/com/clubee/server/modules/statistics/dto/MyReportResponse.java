package com.clubee.server.modules.statistics.dto;

import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.finance.api.PersonalDues;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.task.api.TaskTally;
import java.util.List;

public record MyReportResponse(ClubRefResponse club, ReportRange range, AttendanceTally attendance, TaskTally tasks,
	List<PersonalDues> dues, Contribution contribution) {

	public record Contribution(long total, List<SourceTotal> bySource) {
	}

	public record SourceTotal(String source, long points, long count) {
	}

}
