package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

final class RoleTemplates {

	record Template(PositionRole role, int level, AccessScope.Kind scopeKind, Set<Permission> permissions) {

		boolean grants(Permission permission) {
			return permissions.contains(permission);
		}

	}

	private static final Map<PositionRole, Template> TEMPLATES = build();

	private RoleTemplates() {
	}

	static Template of(PositionRole role) {
		return TEMPLATES.get(role);
	}

	private static Map<PositionRole, Template> build() {
		Set<Permission> boardCommon = union(range("CLB", 1, 7), range("MEM", 1, 12),
			codes("ORG-01", "ORG-02", "ORG-03", "ORG-04", "ORG-11", "ORG-12"), range("TERM", 1, 6), range("REC", 1, 8),
			range("ATT", 1, 8), range("EVT", 1, 13), range("TASK", 1, 7),
			codes("FIN-01", "FIN-04", "FIN-06", "FIN-07", "FIN-08", "FIN-13", "FIN-14", "FIN-15"), range("AST", 1, 5),
			range("DOC", 1, 4), range("NOT", 1, 2), range("KPI", 1, 4), range("RPT", 1, 4));
		Set<Permission> roleAdmin = range("ORG", 5, 10);
		Set<Permission> ledger = codes("FIN-02", "FIN-03", "FIN-05", "FIN-09", "FIN-10", "FIN-11", "FIN-12");
		Set<Permission> departmentLead = union(codes("MEM-01", "MEM-04"), range("TASK", 1, 7), range("ATT", 1, 8),
			codes("NOT-01", "NOT-02", "DOC-01", "DOC-02", "DOC-03", "FIN-01", "FIN-07", "RPT-02"));
		Set<Permission> eventLead = union(
			codes("MEM-01", "EVT-02", "EVT-04", "EVT-06", "EVT-07", "EVT-08", "EVT-09", "EVT-10", "EVT-11", "EVT-12"),
			range("TASK", 1, 7),
			codes("ATT-08", "NOT-01", "NOT-02", "DOC-01", "DOC-02", "DOC-03", "FIN-01", "FIN-07", "FIN-15", "RPT-03"));
		Set<Permission> subcommitteeLead = union(codes("EVT-07"), range("TASK", 1, 7));

		Map<PositionRole, Template> templates = new EnumMap<>(PositionRole.class);
		put(templates, PositionRole.PRESIDENT, 1, AccessScope.Kind.CLUB, union(boardCommon, roleAdmin));
		put(templates, PositionRole.VICE_PRESIDENT, 2, AccessScope.Kind.CLUB, union(boardCommon, roleAdmin));
		put(templates, PositionRole.TREASURER, 2, AccessScope.Kind.CLUB, union(boardCommon, ledger));
		put(templates, PositionRole.DEPARTMENT_HEAD, 3, AccessScope.Kind.DEPARTMENT, departmentLead);
		put(templates, PositionRole.DEPARTMENT_VICE_HEAD, 3, AccessScope.Kind.DEPARTMENT, departmentLead);
		put(templates, PositionRole.EVENT_LEAD, 3, AccessScope.Kind.EVENT, eventLead);
		put(templates, PositionRole.SUBCOMMITTEE_LEAD, 4, AccessScope.Kind.SUBCOMMITTEE, subcommitteeLead);
		return Collections.unmodifiableMap(templates);
	}

	private static void put(Map<PositionRole, Template> templates, PositionRole role, int level,
		AccessScope.Kind scopeKind, Set<Permission> permissions) {
		templates.put(role, new Template(role, level, scopeKind, Collections.unmodifiableSet(permissions)));
	}

	private static Set<Permission> range(String module, int from, int to) {
		EnumSet<Permission> permissions = EnumSet.noneOf(Permission.class);
		for (int number = from; number <= to; number++) {
			permissions.add(require(module + "-" + String.format("%02d", number)));
		}
		return permissions;
	}

	private static Set<Permission> codes(String... codes) {
		EnumSet<Permission> permissions = EnumSet.noneOf(Permission.class);
		for (String code : codes) {
			permissions.add(require(code));
		}
		return permissions;
	}

	@SafeVarargs
	private static Set<Permission> union(Set<Permission>... sets) {
		EnumSet<Permission> permissions = EnumSet.noneOf(Permission.class);
		for (Set<Permission> set : sets) {
			permissions.addAll(set);
		}
		return permissions;
	}

	private static Permission require(String code) {
		return Permission.fromCode(code).orElseThrow(() -> new IllegalStateException(code));
	}

}
