package com.clubee.server.modules.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class MembershipIT {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

	@Autowired
	private MembershipProvisioning provisioning;

	@Autowired
	private MembershipQuery query;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void founderIsCurrentRosterMember() {
		UUID clubId = UUID.randomUUID();
		UUID accountId = UUID.randomUUID();

		MembershipView founder = provisioning.addFounder(clubId, accountId, TODAY);

		assertThat(query.findCurrent(clubId, accountId)).contains(founder);
		assertThat(query.findCurrentByAccount(accountId)).containsExactly(founder);
		assertThat(query.findCurrentByAccountInClubs(accountId, List.of(clubId, UUID.randomUUID())))
			.containsExactly(founder);
		assertThat(query.countRoster(clubId)).isEqualTo(1);
	}

	@Test
	void activeMembersAreLimitedToTheRequestedClub() {
		UUID clubId = UUID.randomUUID();
		MembershipView active = provisioning.addFounder(clubId, UUID.randomUUID(), TODAY);
		for (MemberStatus status : List.of(MemberStatus.PENDING, MemberStatus.PROBATION, MemberStatus.ON_LEAVE,
				MemberStatus.LEFT)) {
			MembershipView member = provisioning.addFounder(clubId, UUID.randomUUID(), TODAY);
			jdbcTemplate.update("UPDATE membership SET status = ?, left_on = ? WHERE id = ?", status.name(),
				status == MemberStatus.LEFT ? TODAY : null, member.id());
		}
		provisioning.addFounder(UUID.randomUUID(), UUID.randomUUID(), TODAY);

		assertThat(query.findActiveByClub(clubId)).containsExactly(active);
		assertThat(query.findActiveByClub(UUID.randomUUID())).isEmpty();
	}

	@Test
	void onePersonHasAtMostOneCurrentMembershipPerClub() {
		UUID clubId = UUID.randomUUID();
		UUID accountId = UUID.randomUUID();
		provisioning.addFounder(clubId, accountId, TODAY);

		assertThatThrownBy(() -> provisioning.addFounder(clubId, accountId, TODAY))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void leftMembershipIsNotCurrentAndAllowsRejoining() {
		UUID clubId = UUID.randomUUID();
		UUID accountId = UUID.randomUUID();
		MembershipView first = provisioning.addFounder(clubId, accountId, TODAY);
		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE id = ?", TODAY, first.id());

		assertThat(query.findCurrent(clubId, accountId)).isEmpty();
		assertThat(query.countRoster(clubId)).isZero();

		MembershipView again = provisioning.addFounder(clubId, accountId, TODAY);

		assertThat(query.findCurrent(clubId, accountId)).map(MembershipView::id).contains(again.id());
	}

	@Test
	void pendingMemberIsCurrentButNotOnRoster() {
		UUID clubId = UUID.randomUUID();
		UUID accountId = UUID.randomUUID();
		MembershipView founder = provisioning.addFounder(clubId, accountId, TODAY);
		jdbcTemplate.update("UPDATE membership SET status = 'PENDING' WHERE id = ?", founder.id());

		assertThat(query.findCurrent(clubId, accountId)).map(MembershipView::status).contains(MemberStatus.PENDING);
		assertThat(query.countRoster(clubId)).isZero();
	}

	@Test
	void statusCheckRejectsUnknownValue() {
		MembershipView founder = provisioning.addFounder(UUID.randomUUID(), UUID.randomUUID(), TODAY);

		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE membership SET status = 'BANNED' WHERE id = ?",
			founder.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void leftOnIsSetExactlyWhenLeft() {
		MembershipView founder = provisioning.addFounder(UUID.randomUUID(), UUID.randomUUID(), TODAY);

		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE membership SET status = 'LEFT' WHERE id = ?",
			founder.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE membership SET left_on = ? WHERE id = ?", TODAY,
			founder.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

}
