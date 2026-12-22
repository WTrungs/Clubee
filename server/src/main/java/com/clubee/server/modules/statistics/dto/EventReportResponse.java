package com.clubee.server.modules.statistics.dto;

import com.clubee.server.modules.attendance.api.EventDayTally;
import com.clubee.server.modules.task.api.TaskProgress;
import java.util.List;
import java.util.UUID;

public record EventReportResponse(Registrations registrations, List<EventDayTally> attendance, Tasks tasks,
	List<StaffRow> staff, Fund fund) {

	public record Registrations(Integer capacity, long confirmed, long waitlisted, long reconfirmPending,
		long cancelled, long guests, long guestsCheckedIn) {
	}

	public record Tasks(TaskCounts total, List<SubcommitteeRow> subcommittees) {
	}

	public record SubcommitteeRow(UUID id, String name, TaskCounts counts) {
	}

	public record TaskCounts(long total, long assigned, long inProgress, long pendingReview, long done,
		long overdue) {

		public static TaskCounts of(TaskProgress progress) {
			return new TaskCounts(progress.total(), progress.assigned(), progress.inProgress(),
				progress.pendingReview(), progress.done(), progress.overdue());
		}

	}

	public record StaffRow(Person person, String subcommitteeName, String role, long open, long done, long overdue,
		long presentDays, long days) {
	}

	public record Person(UUID id, String fullName) {
	}

	public record Fund(long balance, long income, long expense, Long pendingCount, Long pendingAmount,
		long openAdvanceCount) {
	}

}
