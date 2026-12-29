package com.clubee.server.seed;

import com.clubee.server.modules.roster.api.RosterProvisioning;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class RosterSeeder {

	private final RosterProvisioning roster;

	public RosterSeeder(RosterProvisioning roster) {
		this.roster = roster;
	}

	public void seed(SeedContext context) {
		context.findClub(SeedKeys.CLUB_GUITAR).ifPresent(clubId ->
			roster.createLeaveRequestIfMissing(clubId, context.account(SeedKeys.EMAIL_KHOA),
				"Em cần tạm ngưng tham gia để tập trung hoàn thành đồ án học kỳ."));
	}
}
