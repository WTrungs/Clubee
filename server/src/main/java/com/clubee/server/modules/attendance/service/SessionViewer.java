package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

record SessionViewer(UUID accountId, ClubStanding standing) {

	private static final Set<Permission> DUTIES = EnumSet.of(Permission.ATT_02, Permission.ATT_03, Permission.ATT_04,
		Permission.ATT_05, Permission.ATT_06);

	boolean manages(Session session) {
		return standing.working() && (created(session)
			|| DUTIES.stream().anyMatch(duty -> standing.has(duty, session.getDepartmentId())));
	}

	boolean can(Permission permission, Session session) {
		return standing.working() && (created(session) || standing.has(permission, session.getDepartmentId()));
	}

	boolean holds(Permission permission, Session session) {
		return standing.working() && standing.has(permission, session.getDepartmentId());
	}

	boolean editsAnytime() {
		return standing.working() && standing.has(Permission.ATT_07);
	}

	boolean belongsTo(Session session) {
		return standing.working() && (session.getDepartmentId() == null
			|| session.getDepartmentId().equals(standing.mainDepartmentId()));
	}

	private boolean created(Session session) {
		return session.getCreatedBy().equals(accountId);
	}

}
