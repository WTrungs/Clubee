package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import org.junit.jupiter.api.Test;

class RoleTemplatesTest {

	@Test
	void everyRoleHasTemplateWithWebLevelsAndScopes() {
		for (PositionRole role : PositionRole.values()) {
			if (role == PositionRole.CUSTOM || role == PositionRole.EVENT_CUSTOM) {
				assertThat(RoleTemplates.of(role)).isNull();
				continue;
			}
			assertThat(RoleTemplates.of(role)).isNotNull();
		}
		assertThat(RoleTemplates.of(PositionRole.PRESIDENT).level()).isEqualTo(1);
		assertThat(RoleTemplates.of(PositionRole.TREASURER).level()).isEqualTo(2);
		assertThat(RoleTemplates.of(PositionRole.DEPARTMENT_HEAD).scopeKind()).isEqualTo(AccessScope.Kind.DEPARTMENT);
		assertThat(RoleTemplates.of(PositionRole.EVENT_LEAD).scopeKind()).isEqualTo(AccessScope.Kind.EVENT);
		assertThat(RoleTemplates.of(PositionRole.SUBCOMMITTEE_LEAD).level()).isEqualTo(4);
	}

	@Test
	void templatesMatchWebPermissionCounts() {
		assertThat(RoleTemplates.of(PositionRole.PRESIDENT).permissions()).hasSize(100);
		assertThat(RoleTemplates.of(PositionRole.VICE_PRESIDENT).permissions()).hasSize(100);
		assertThat(RoleTemplates.of(PositionRole.TREASURER).permissions()).hasSize(101);
		assertThat(RoleTemplates.of(PositionRole.DEPARTMENT_HEAD).permissions()).hasSize(25);
		assertThat(RoleTemplates.of(PositionRole.EVENT_LEAD).permissions()).hasSize(27);
		assertThat(RoleTemplates.of(PositionRole.SUBCOMMITTEE_LEAD).permissions()).hasSize(8);
	}

	@Test
	void treasurerKeepsLedgerAndPresidentDoesNot() {
		RoleTemplates.Template treasurer = RoleTemplates.of(PositionRole.TREASURER);
		for (Permission ledger : new Permission[] {Permission.FIN_02, Permission.FIN_03, Permission.FIN_05,
			Permission.FIN_09, Permission.FIN_10, Permission.FIN_11, Permission.FIN_12}) {
			assertThat(treasurer.grants(ledger)).isTrue();
			assertThat(RoleTemplates.of(PositionRole.PRESIDENT).grants(ledger)).isFalse();
		}
		assertThat(treasurer.grants(Permission.ORG_05)).isFalse();
		assertThat(RoleTemplates.of(PositionRole.PRESIDENT).grants(Permission.ORG_05)).isTrue();
		assertThat(RoleTemplates.of(PositionRole.PRESIDENT).grants(Permission.FIN_04)).isTrue();
	}

	@Test
	void everyTemplatePermissionIsUsableAtTemplateScope() {
		for (PositionRole role : PositionRole.values()) {
			if (role == PositionRole.CUSTOM || role == PositionRole.EVENT_CUSTOM) continue;
			RoleTemplates.Template template = RoleTemplates.of(role);
			for (String code : template.permissions()) {
				Permission permission = Permission.fromCode(code).orElseThrow();
				assertThat(permission.scopes()).as("%s on %s", permission, role).contains(template.scopeKind());
			}
		}
	}

	@Test
	void approvalsStayWithClubWideRoles() {
		for (PositionRole role : PositionRole.values()) {
			if (role == PositionRole.CUSTOM || role == PositionRole.EVENT_CUSTOM) continue;
			RoleTemplates.Template template = RoleTemplates.of(role);
			if (template.scopeKind() != AccessScope.Kind.CLUB) {
				assertThat(template.permissions()).doesNotContain("FIN-04", "FIN-06",
					"FIN-08");
			}
		}
	}

	@Test
	void leadsProposeButDoNotApprove() {
		for (PositionRole role : new PositionRole[] {PositionRole.DEPARTMENT_HEAD, PositionRole.DEPARTMENT_VICE_HEAD,
			PositionRole.EVENT_LEAD}) {
			RoleTemplates.Template template = RoleTemplates.of(role);
			assertThat(template.grants(Permission.FIN_01)).isTrue();
			assertThat(template.grants(Permission.FIN_07)).isTrue();
			assertThat(template.grants(Permission.FIN_04)).isFalse();
			assertThat(template.grants(Permission.FIN_08)).isFalse();
		}
		assertThat(RoleTemplates.of(PositionRole.EVENT_LEAD).grants(Permission.FIN_15)).isTrue();
		assertThat(RoleTemplates.of(PositionRole.DEPARTMENT_HEAD).grants(Permission.FIN_15)).isFalse();
	}

}
