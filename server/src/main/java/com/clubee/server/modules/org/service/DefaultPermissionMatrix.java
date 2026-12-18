package com.clubee.server.modules.org.service;

import static com.clubee.server.modules.org.api.PositionRole.DEPARTMENT_HEAD;
import static com.clubee.server.modules.org.api.PositionRole.DEPARTMENT_VICE_HEAD;
import static com.clubee.server.modules.org.api.PositionRole.EVENT_LEAD;
import static com.clubee.server.modules.org.api.PositionRole.PRESIDENT;
import static com.clubee.server.modules.org.api.PositionRole.SUBCOMMITTEE_LEAD;
import static com.clubee.server.modules.org.api.PositionRole.TREASURER;
import static com.clubee.server.modules.org.api.PositionRole.VICE_PRESIDENT;

import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

final class DefaultPermissionMatrix {

	record Cell(boolean enabled, boolean locked) {
	}

	private static final Cell ON = new Cell(true, false);

	private static final Cell OFF = new Cell(false, false);

	private static final Cell LOCKED_ON = new Cell(true, true);

	private static final Cell LOCKED_OFF = new Cell(false, true);

	private static final Map<PermissionKey, Map<PositionRole, Cell>> CELLS = build();

	private DefaultPermissionMatrix() {
	}

	static Optional<Cell> cell(PositionRole role, PermissionKey permission) {
		return Optional.ofNullable(CELLS.get(permission).get(role));
	}

	static boolean allows(PositionRole role, PermissionKey permission) {
		return cell(role, permission).map(Cell::enabled).orElse(false);
	}

	static Map<PositionRole, Cell> row(PermissionKey permission) {
		return CELLS.get(permission);
	}

	private static Map<PermissionKey, Map<PositionRole, Cell>> build() {
		Map<PermissionKey, Map<PositionRole, Cell>> cells = new EnumMap<>(PermissionKey.class);
		put(cells, PermissionKey.CONFIGURE_CLUB, board());
		put(cells, PermissionKey.MANAGE_TERMS, board());
		put(cells, PermissionKey.MANAGE_DEPARTMENTS, board());
		put(cells, PermissionKey.ASSIGN_POSITIONS, with(board(), PRESIDENT, LOCKED_ON));
		put(cells, PermissionKey.EDIT_PERMISSIONS, with(with(empty(), PRESIDENT, LOCKED_ON), VICE_PRESIDENT, ON));
		put(cells, PermissionKey.MANAGE_MEMBERS, board());
		put(cells, PermissionKey.CREATE_EVENT, board());
		put(cells, PermissionKey.APPROVE_EVENT, board());
		put(cells, PermissionKey.RUN_EVENT, with(board(), EVENT_LEAD, ON));
		put(cells, PermissionKey.MANAGE_EVENT_STAFF, with(with(board(), EVENT_LEAD, ON), SUBCOMMITTEE_LEAD, ON));
		put(cells, PermissionKey.ASSIGN_TASK,
			with(with(boardAndDepartmentLeads(), EVENT_LEAD, ON), SUBCOMMITTEE_LEAD, ON));
		put(cells, PermissionKey.MANAGE_SESSIONS, boardAndDepartmentLeads());
		put(cells, PermissionKey.SEND_ANNOUNCEMENT, with(boardAndDepartmentLeads(), EVENT_LEAD, ON));
		put(cells, PermissionKey.MANAGE_DOCUMENTS, with(boardAndDepartmentLeads(), EVENT_LEAD, ON));
		put(cells, PermissionKey.MANAGE_ASSETS, board());
		put(cells, PermissionKey.PROPOSE_EXPENSE, with(boardAndDepartmentLeads(), EVENT_LEAD, ON));
		put(cells, PermissionKey.APPROVE_EXPENSE, with(board(), EVENT_LEAD, LOCKED_OFF));
		put(cells, PermissionKey.RECORD_LEDGER,
			with(with(with(empty(), PRESIDENT, OFF), VICE_PRESIDENT, OFF), TREASURER, ON));
		return Collections.unmodifiableMap(cells);
	}

	private static void put(Map<PermissionKey, Map<PositionRole, Cell>> cells, PermissionKey permission,
		Map<PositionRole, Cell> row) {
		cells.put(permission, Collections.unmodifiableMap(row));
	}

	private static Map<PositionRole, Cell> empty() {
		return new EnumMap<>(PositionRole.class);
	}

	private static Map<PositionRole, Cell> board() {
		Map<PositionRole, Cell> row = empty();
		for (PositionRole role : PositionRole.BOARD) {
			row.put(role, ON);
		}
		return row;
	}

	private static Map<PositionRole, Cell> boardAndDepartmentLeads() {
		return with(with(board(), DEPARTMENT_HEAD, ON), DEPARTMENT_VICE_HEAD, ON);
	}

	private static Map<PositionRole, Cell> with(Map<PositionRole, Cell> row, PositionRole role, Cell cell) {
		row.put(role, cell);
		return row;
	}

}
