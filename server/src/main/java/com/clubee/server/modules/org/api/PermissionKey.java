package com.clubee.server.modules.org.api;

import java.util.Set;

public enum PermissionKey {

	CONFIGURE_CLUB,
	MANAGE_TERMS,
	MANAGE_DEPARTMENTS,
	ASSIGN_POSITIONS,
	EDIT_PERMISSIONS,
	MANAGE_MEMBERS,
	CREATE_EVENT,
	APPROVE_EVENT,
	RUN_EVENT,
	MANAGE_EVENT_STAFF,
	ASSIGN_TASK,
	MANAGE_SESSIONS,
	SEND_ANNOUNCEMENT,
	MANAGE_DOCUMENTS,
	MANAGE_ASSETS,
	PROPOSE_EXPENSE,
	APPROVE_EXPENSE,
	RECORD_LEDGER;

	public Set<String> codes() {
		return switch (this) {
			case CONFIGURE_CLUB -> Set.of("CLB-01", "CLB-02");
			case MANAGE_TERMS -> Set.of("TERM-01");
			case MANAGE_DEPARTMENTS -> Set.of("ORG-01");
			case ASSIGN_POSITIONS -> Set.of("ORG-11");
			case EDIT_PERMISSIONS -> Set.of("ORG-06");
			case MANAGE_MEMBERS -> Set.of("MEM-04", "MEM-06");
			case CREATE_EVENT -> Set.of("EVT-01");
			case APPROVE_EVENT -> Set.of("EVT-05");
			case RUN_EVENT -> Set.of("EVT-04");
			case MANAGE_EVENT_STAFF -> Set.of("EVT-08");
			case ASSIGN_TASK -> Set.of("TASK-01");
			case MANAGE_SESSIONS -> Set.of("ATT-01");
			case SEND_ANNOUNCEMENT -> Set.of("NOT-01");
			case MANAGE_DOCUMENTS -> Set.of("DOC-01");
			case MANAGE_ASSETS -> Set.of("AST-01");
			case PROPOSE_EXPENSE -> Set.of("FIN-01");
			case APPROVE_EXPENSE -> Set.of("FIN-04");
			case RECORD_LEDGER -> Set.of("FIN-03");
		};
	}

}
