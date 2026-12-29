package com.clubee.server.modules.task.entity;

public enum TaskScopeType {

	CLUB,
	DEPARTMENT,
	EVENT,
	SUBCOMMITTEE;

	public boolean ofEvent() {
		return this == EVENT || this == SUBCOMMITTEE;
	}

}
