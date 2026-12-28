package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import java.util.List;

final class RoleTemplates {

	record Template(PositionRole key, int level, ScopeType scope, String color, List<String> permissions) {
		com.clubee.server.modules.org.api.AccessScope.Kind scopeKind() {
			return com.clubee.server.modules.org.api.AccessScope.Kind.valueOf(scope.name());
		}

		boolean grants(com.clubee.server.modules.org.api.Permission permission) {
			return permissions.contains(permission.code());
		}
	}

	static final List<Template> ALL = List.of(
		new Template(PositionRole.JUDGE, 5, ScopeType.RECRUITMENT, "violet", List.of("REC-01")),
		new Template(PositionRole.PRESIDENT, 1, ScopeType.CLUB, "navy", List.of(
			"CLB-01", "CLB-02", "CLB-03", "CLB-04", "CLB-05", "CLB-06", "CLB-07", "MEM-01",
			"MEM-02", "MEM-03", "MEM-04", "MEM-05", "MEM-06", "MEM-07", "MEM-08", "MEM-09",
			"MEM-10", "MEM-11", "MEM-12", "ORG-01", "ORG-02", "ORG-03", "ORG-04", "ORG-11",
			"ORG-12", "TERM-01", "TERM-02", "TERM-03", "TERM-04", "TERM-05", "TERM-06", "REC-01",
			"REC-02", "REC-03", "REC-04", "REC-05", "REC-06", "REC-07", "REC-08", "ATT-01",
			"ATT-02", "ATT-03", "ATT-04", "ATT-05", "ATT-06", "ATT-07", "ATT-08", "EVT-01",
			"EVT-02", "EVT-03", "EVT-04", "EVT-05", "EVT-06", "EVT-07", "EVT-08", "EVT-09",
			"EVT-10", "EVT-11", "EVT-12", "EVT-13", "TASK-01", "TASK-02", "TASK-03", "TASK-04",
			"TASK-05", "TASK-06", "TASK-07", "FIN-01", "FIN-04", "FIN-06", "FIN-07", "FIN-08",
			"FIN-13", "FIN-14", "FIN-15", "AST-01", "AST-02", "AST-03", "AST-04", "AST-05",
			"DOC-01", "DOC-02", "DOC-03", "DOC-04", "NOT-01", "NOT-02", "KPI-01", "KPI-02",
			"KPI-03", "KPI-04", "RPT-01", "RPT-02", "RPT-03", "RPT-04", "ORG-05", "ORG-06",
			"ORG-07", "ORG-08", "ORG-09", "ORG-10")),
		new Template(PositionRole.VICE_PRESIDENT, 2, ScopeType.CLUB, "blue", List.of(
			"CLB-01", "CLB-02", "CLB-03", "CLB-04", "CLB-05", "CLB-06", "CLB-07", "MEM-01",
			"MEM-02", "MEM-03", "MEM-04", "MEM-05", "MEM-06", "MEM-07", "MEM-08", "MEM-09",
			"MEM-10", "MEM-11", "MEM-12", "ORG-01", "ORG-02", "ORG-03", "ORG-04", "ORG-11",
			"ORG-12", "TERM-01", "TERM-02", "TERM-03", "TERM-04", "TERM-05", "TERM-06", "REC-01",
			"REC-02", "REC-03", "REC-04", "REC-05", "REC-06", "REC-07", "REC-08", "ATT-01",
			"ATT-02", "ATT-03", "ATT-04", "ATT-05", "ATT-06", "ATT-07", "ATT-08", "EVT-01",
			"EVT-02", "EVT-03", "EVT-04", "EVT-05", "EVT-06", "EVT-07", "EVT-08", "EVT-09",
			"EVT-10", "EVT-11", "EVT-12", "EVT-13", "TASK-01", "TASK-02", "TASK-03", "TASK-04",
			"TASK-05", "TASK-06", "TASK-07", "FIN-01", "FIN-04", "FIN-06", "FIN-07", "FIN-08",
			"FIN-13", "FIN-14", "FIN-15", "AST-01", "AST-02", "AST-03", "AST-04", "AST-05",
			"DOC-01", "DOC-02", "DOC-03", "DOC-04", "NOT-01", "NOT-02", "KPI-01", "KPI-02",
			"KPI-03", "KPI-04", "RPT-01", "RPT-02", "RPT-03", "RPT-04", "ORG-05", "ORG-06",
			"ORG-07", "ORG-08", "ORG-09", "ORG-10")),
		new Template(PositionRole.TREASURER, 2, ScopeType.CLUB, "green", List.of(
			"CLB-01", "CLB-02", "CLB-03", "CLB-04", "CLB-05", "CLB-06", "CLB-07", "MEM-01",
			"MEM-02", "MEM-03", "MEM-04", "MEM-05", "MEM-06", "MEM-07", "MEM-08", "MEM-09",
			"MEM-10", "MEM-11", "MEM-12", "ORG-01", "ORG-02", "ORG-03", "ORG-04", "ORG-11",
			"ORG-12", "TERM-01", "TERM-02", "TERM-03", "TERM-04", "TERM-05", "TERM-06", "REC-01",
			"REC-02", "REC-03", "REC-04", "REC-05", "REC-06", "REC-07", "REC-08", "ATT-01",
			"ATT-02", "ATT-03", "ATT-04", "ATT-05", "ATT-06", "ATT-07", "ATT-08", "EVT-01",
			"EVT-02", "EVT-03", "EVT-04", "EVT-05", "EVT-06", "EVT-07", "EVT-08", "EVT-09",
			"EVT-10", "EVT-11", "EVT-12", "EVT-13", "TASK-01", "TASK-02", "TASK-03", "TASK-04",
			"TASK-05", "TASK-06", "TASK-07", "FIN-01", "FIN-04", "FIN-06", "FIN-07", "FIN-08",
			"FIN-13", "FIN-14", "FIN-15", "AST-01", "AST-02", "AST-03", "AST-04", "AST-05",
			"DOC-01", "DOC-02", "DOC-03", "DOC-04", "NOT-01", "NOT-02", "KPI-01", "KPI-02",
			"KPI-03", "KPI-04", "RPT-01", "RPT-02", "RPT-03", "RPT-04", "FIN-02", "FIN-03",
			"FIN-05", "FIN-09", "FIN-10", "FIN-11", "FIN-12")),
		new Template(PositionRole.DEPARTMENT_HEAD, 3, ScopeType.DEPARTMENT, "teal", List.of(
			"MEM-01", "MEM-04", "TASK-01", "TASK-02", "TASK-03", "TASK-04", "TASK-05", "TASK-06",
			"TASK-07", "ATT-01", "ATT-02", "ATT-03", "ATT-04", "ATT-05", "ATT-06", "ATT-07",
			"ATT-08", "NOT-01", "NOT-02", "DOC-01", "DOC-02", "DOC-03", "FIN-01", "FIN-07",
			"RPT-02")),
		new Template(PositionRole.DEPARTMENT_VICE_HEAD, 3, ScopeType.DEPARTMENT, "slate", List.of(
			"MEM-01", "MEM-04", "TASK-01", "TASK-02", "TASK-03", "TASK-04", "TASK-05", "TASK-06",
			"TASK-07", "ATT-01", "ATT-02", "ATT-03", "ATT-04", "ATT-05", "ATT-06", "ATT-07",
			"ATT-08", "NOT-01", "NOT-02", "DOC-01", "DOC-02", "DOC-03", "FIN-01", "FIN-07",
			"RPT-02")),
		new Template(PositionRole.EVENT_LEAD, 3, ScopeType.EVENT, "amber", List.of(
			"MEM-01", "EVT-02", "EVT-04", "EVT-06", "EVT-07", "EVT-08", "EVT-09", "EVT-10",
			"EVT-11", "EVT-12", "TASK-01", "TASK-02", "TASK-03", "TASK-04", "TASK-05", "TASK-06",
			"TASK-07", "ATT-08", "NOT-01", "NOT-02", "DOC-01", "DOC-02", "DOC-03", "FIN-01",
			"FIN-07", "FIN-15", "RPT-03")),
		new Template(PositionRole.SUBCOMMITTEE_LEAD, 4, ScopeType.SUBCOMMITTEE, "orange", List.of(
			"EVT-07", "TASK-01", "TASK-02", "TASK-03", "TASK-04", "TASK-05", "TASK-06", "TASK-07")));

	private RoleTemplates() {
	}

	static Template of(PositionRole role) {
		return ALL.stream().filter(template -> template.key() == role).findFirst().orElse(null);
	}

}
