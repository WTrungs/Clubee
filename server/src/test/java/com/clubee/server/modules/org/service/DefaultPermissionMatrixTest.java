package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.service.DefaultPermissionMatrix.Cell;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DefaultPermissionMatrixTest {

	@ParameterizedTest
	@CsvSource({
		"CONFIGURE_CLUB, 3",
		"MANAGE_TERMS, 3",
		"MANAGE_DEPARTMENTS, 3",
		"ASSIGN_POSITIONS, 3",
		"EDIT_PERMISSIONS, 2",
		"MANAGE_MEMBERS, 3",
		"CREATE_EVENT, 3",
		"APPROVE_EVENT, 3",
		"RUN_EVENT, 4",
		"MANAGE_EVENT_STAFF, 5",
		"ASSIGN_TASK, 7",
		"MANAGE_SESSIONS, 5",
		"SEND_ANNOUNCEMENT, 6",
		"MANAGE_DOCUMENTS, 6",
		"MANAGE_ASSETS, 3",
		"PROPOSE_EXPENSE, 6",
		"APPROVE_EXPENSE, 4",
		"RECORD_LEDGER, 3"
	})
	void everyPermissionHasExpectedNumberOfCells(PermissionKey permission, int cells) {
		assertThat(DefaultPermissionMatrix.row(permission)).hasSize(cells);
	}

	@Test
	void lockedCellsMatchFixedLimits() {
		assertThat(DefaultPermissionMatrix.cell(PositionRole.PRESIDENT, PermissionKey.ASSIGN_POSITIONS))
			.contains(new Cell(true, true));
		assertThat(DefaultPermissionMatrix.cell(PositionRole.PRESIDENT, PermissionKey.EDIT_PERMISSIONS))
			.contains(new Cell(true, true));
		assertThat(DefaultPermissionMatrix.cell(PositionRole.VICE_PRESIDENT, PermissionKey.EDIT_PERMISSIONS))
			.contains(new Cell(true, false));
		assertThat(DefaultPermissionMatrix.cell(PositionRole.EVENT_LEAD, PermissionKey.APPROVE_EXPENSE))
			.contains(new Cell(false, true));
	}

	@Test
	void treasurerCannotEditPermissionsButKeepsLedger() {
		assertThat(DefaultPermissionMatrix.cell(PositionRole.TREASURER, PermissionKey.EDIT_PERMISSIONS)).isEmpty();
		assertThat(DefaultPermissionMatrix.allows(PositionRole.TREASURER, PermissionKey.RECORD_LEDGER)).isTrue();
		assertThat(DefaultPermissionMatrix.allows(PositionRole.PRESIDENT, PermissionKey.RECORD_LEDGER)).isFalse();
		assertThat(DefaultPermissionMatrix.allows(PositionRole.VICE_PRESIDENT, PermissionKey.RECORD_LEDGER)).isFalse();
	}

	@Test
	void departmentLeadsGetOnlyDepartmentWork() {
		for (PermissionKey permission : PermissionKey.values()) {
			boolean expected = switch (permission) {
				case ASSIGN_TASK, MANAGE_SESSIONS, SEND_ANNOUNCEMENT, MANAGE_DOCUMENTS, PROPOSE_EXPENSE -> true;
				default -> false;
			};
			assertThat(DefaultPermissionMatrix.allows(PositionRole.DEPARTMENT_HEAD, permission))
				.as(permission.name())
				.isEqualTo(expected);
		}
	}

}
