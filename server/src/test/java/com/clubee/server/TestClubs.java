package com.clubee.server;

import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.club.dto.CreateClubRequest;
import com.clubee.server.modules.club.service.ClubService;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.TestPositionFixtures;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

@TestComponent
public class TestClubs {

	private final AccountRepository accounts;

	private final ClubService clubs;

	private final MembershipRepository memberships;

	private final PositionAssignmentRepository positions;

	private final ClubRoleRepository roles;

	private final TermApi terms;

	private final JdbcTemplate jdbc;

	private final Clock clock;

	TestClubs(AccountRepository accounts, ClubService clubs, MembershipRepository memberships,
		PositionAssignmentRepository positions, ClubRoleRepository roles, TermApi terms, JdbcTemplate jdbc,
		Clock clock) {
		this.accounts = accounts;
		this.clubs = clubs;
		this.memberships = memberships;
		this.positions = positions;
		this.roles = roles;
		this.terms = terms;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	public LocalDate today() {
		return LocalDate.now(clock);
	}

	public UUID account(String fullName) {
		Account account = Account.register("u-" + UUID.randomUUID() + "@example.com", fullName, "khong-dang-nhap");
		account.activate();
		return accounts.saveAndFlush(account).getId();
	}

	public UUID club(UUID founderId) {
		String name = "CLB " + UUID.randomUUID();
		return UUID.fromString(clubs.create(founderId, new CreateClubRequest(name, "TEST", "Học thuật", "Câu lạc bộ dùng để thử."))
			.id());
	}

	public UUID member(UUID clubId, String fullName) {
		return member(clubId, fullName, MemberStatus.ACTIVE);
	}

	public UUID member(UUID clubId, String fullName, MemberStatus status) {
		UUID accountId = account(fullName);
		join(clubId, accountId, status);
		return accountId;
	}

	public Membership join(UUID clubId, UUID accountId, MemberStatus status) {
		return memberships.saveAndFlush(Membership.of(clubId, accountId, status, today(), null, null));
	}

	public void holdsClubPosition(UUID clubId, UUID accountId, PositionRole role) {
		positions.saveAndFlush(TestPositionFixtures.standing(jdbc, roles, terms, clubId, accountId, role,
			ScopeType.CLUB, clubId, today()));
	}

	public void leave(UUID clubId, UUID accountId) {
		Membership membership = memberships.findByClubIdAndAccountIdAndStatusNot(clubId, accountId, MemberStatus.LEFT)
			.orElseThrow();
		membership.leave(MembershipExit.RESIGNED, "Bận học", today());
		memberships.saveAndFlush(membership);
	}

	public void dissolve(UUID clubId) {
		jdbc.update("UPDATE club SET status = 'DISSOLVED' WHERE id = ?", clubId);
	}

}
