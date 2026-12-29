package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.term.api.TermProvisioning;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & e2e")
@Order(1)
class HandoverE2eSeeder implements ApplicationRunner {
	private final AccountProvisioning accounts;
	private final ClubProvisioning clubs;
	private final TermProvisioning terms;
	private final MembershipProvisioning memberships;
	private final OrgProvisioning organization;
	private final SeedClock clock;

	HandoverE2eSeeder(AccountProvisioning accounts, ClubProvisioning clubs, TermProvisioning terms,
		MembershipProvisioning memberships, OrgProvisioning organization, SeedClock clock) {
		this.accounts = accounts;
		this.clubs = clubs;
		this.terms = terms;
		this.memberships = memberships;
		this.organization = organization;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		UUID owner = accounts.findIdByEmail(SeedKeys.EMAIL_ANH).orElseThrow();
		var members = List.of(SeedKeys.EMAIL_LINH, SeedKeys.EMAIL_HA, SeedKeys.EMAIL_BAO).stream()
			.map(email -> accounts.findIdByEmail(email).orElseThrow()).toList();
		for (String viewport : List.of("mobile360", "desktop1440")) {
			for (String scenario : List.of("election", "catalog", "complete", "version", "document", "substitute", "member")) {
				String name = "CLB E2E Bàn giao " + viewport + " " + scenario;
				clubs.createIfMissing(owner, new NewClub(name, "E2E", "Kiểm thử", "CLB kiểm thử bàn giao nhiệm kỳ."));
				UUID club = clubs.findIdByName(name).orElseThrow();
				UUID term = terms.configureRunningTerm(club, "Nhiệm kỳ kiểm thử", clock.day(-40), clock.day(330));
				organization.alignFounderPosition(club, owner, term, clock.day(-40), clock.day(330));
				for (UUID member : members) {
					memberships.createIfMissing(new MembershipSeed(club, member, MemberStatus.ACTIVE,
						clock.day(-40), null, null, clock.dayAt(-40, 12), "Thành viên kiểm thử bàn giao.",
						null, null, null, null, null, owner));
				}
			}
		}
	}
}
