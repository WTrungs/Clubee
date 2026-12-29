package com.clubee.server.modules.statistics.service;

import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.contribution.api.ContributionTotals;
import com.clubee.server.modules.finance.api.PersonalDues;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.statistics.dto.ClubRefResponse;
import com.clubee.server.modules.statistics.dto.MyReportResponse;
import com.clubee.server.modules.task.api.TaskTally;
import java.util.List;

record MyReport(ClubSnapshot club, ReportRange range, AttendanceTally attendance, TaskTally tasks,
	List<PersonalDues> dues, ContributionTotals contribution) {

	MyReportResponse toResponse() {
		return new MyReportResponse(new ClubRefResponse(club.id(), club.name()), range, attendance, tasks, dues,
			new MyReportResponse.Contribution(contribution.total(), contribution.bySource().stream()
				.map(row -> new MyReportResponse.SourceTotal(row.source(), row.points(), row.count()))
				.toList()));
	}

}
