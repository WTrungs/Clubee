package com.clubee.server.modules.club.api;

/** Hành động cấp CLB mà module khác quyết định, vì còn tùy ban, sự kiện hoặc cài đặt của CLB. */
public enum ScopedClubAction {

	ASSIGN_TASK,
	VIEW_WORKLOAD,
	VIEW_TIMELINE,
	SEND_ANNOUNCEMENT,
	VIEW_DEPARTMENT_REPORTS,
	VIEW_CONTRIBUTION_LEADERBOARD

}
