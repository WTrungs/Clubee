package com.clubee.server.modules.statistics.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.task.api.TaskTally;
import java.util.List;

public record DepartmentReportResponse(ReportDepartmentResponse department, ReportRange range, List<Row> rows) {

	public record Row(PersonName person, MemberStatus status, String positionTitle, TaskTally tasks,
		AttendanceTally attendance) {
	}

}
