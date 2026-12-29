package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.term.api.TermProvisioning;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & e2e")
@Order(1)
class PresidencyTransferE2eSeeder implements ApplicationRunner {
	private final AccountProvisioning accounts;
	private final ClubProvisioning clubs;
	private final TermProvisioning terms;
	private final MembershipProvisioning memberships;
	private final OrgProvisioning organization;
	private final SeedClock clock;
	private final String password;

	PresidencyTransferE2eSeeder(AccountProvisioning accounts, ClubProvisioning clubs, TermProvisioning terms,
		MembershipProvisioning memberships, OrgProvisioning organization, SeedClock clock,
		@Value("${clubee.seed.password}") String password) {
		this.accounts = accounts;
		this.clubs = clubs;
		this.terms = terms;
		this.memberships = memberships;
		this.organization = organization;
		this.clock = clock;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		String holderEmail = "e2e.presidency.holder@demo.test";
		accounts.createIfMissing(new NewAccount(holderEmail, "Chủ nhiệm kiểm thử", password,
			NewAccount.Kind.ACTIVE_USER, null, null, clock.dayAt(-45, 12), null));
		UUID holder = accounts.findIdByEmail(holderEmail).orElseThrow();
		UUID requester = accounts.findIdByEmail(SeedKeys.EMAIL_ANH).orElseThrow();
		for (String viewport : List.of("mobile360", "desktop1440")) {
			for (String scenario : List.of("transfer", "conflict")) {
				String name = "CLB E2E Chuyển quyền " + viewport + " " + scenario;
				clubs.createIfMissing(holder, new NewClub(name, "E2E", "Kiểm thử", "CLB dành riêng cho kiểm thử chuyển quyền."));
				UUID club = clubs.findIdByName(name).orElseThrow();
				UUID term = terms.configureRunningTerm(club, "Nhiệm kỳ kiểm thử", clock.day(-40), clock.day(330));
				organization.alignFounderPosition(club, holder, term, clock.day(-40), clock.day(330));
				memberships.createIfMissing(new MembershipSeed(club, requester, MemberStatus.ACTIVE,
					clock.day(-40), null, null, clock.dayAt(-40, 12), "Thành viên kiểm thử chuyển quyền.",
					null, null, null, null, null, holder));
			}
		}
	}
}
