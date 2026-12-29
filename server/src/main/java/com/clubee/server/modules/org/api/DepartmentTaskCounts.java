package com.clubee.server.modules.org.api;

public record DepartmentTaskCounts(int open, int overdue, int dueSoon) {

	public static final DepartmentTaskCounts NONE = new DepartmentTaskCounts(0, 0, 0);

}
