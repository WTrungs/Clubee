package com.clubee.server.modules.org;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

public final class TestPositionFixtures {
	private TestPositionFixtures() {
	}

	public static PositionAssignment standing(JdbcTemplate jdbc, ClubRoleRepository roles, TermApi terms,
			UUID club, UUID person, PositionRole kind, ScopeType scope, UUID scopeId, LocalDate today) {
		var term = terms.findCurrent(club).orElseThrow();
		var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(club, kind).orElseThrow();
		if (scope == ScopeType.DEPARTMENT) {
			jdbc.update("insert into org_department (id, club_id, term_id, name, description, status, created_at, updated_at, version) values (?, ?, ?, 'Ban thử nghiệm', '', 'ACTIVE', now(), now(), 0) on conflict (id) do nothing", scopeId, club, term.id());
			jdbc.update("update membership set main_department_id = ? where club_id = ? and account_id = ?", scopeId, club, person);
		}
		return PositionAssignment.assigned(club, person, role, scopeId, today, term.endOn(), person, term.id(), null);
	}
}
