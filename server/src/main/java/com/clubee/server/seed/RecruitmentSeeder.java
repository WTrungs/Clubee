package com.clubee.server.seed;

import com.clubee.server.modules.recruitment.api.RecruitmentProvisioning;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class RecruitmentSeeder {

	private final RecruitmentProvisioning recruitment;
	private final SeedClock clock;

	public RecruitmentSeeder(RecruitmentProvisioning recruitment, SeedClock clock) {
		this.recruitment = recruitment;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		var club = context.findClub(SeedKeys.CLUB_GUITAR);
		var department = context.findDepartment(SeedKeys.DEPT_EXTERNAL);
		if (club.isEmpty() || department.isEmpty()) {
			return;
		}
		var actor = context.account(SeedKeys.EMAIL_ANH);
		var judges = List.of(context.account(SeedKeys.EMAIL_HA), context.account(SeedKeys.EMAIL_HUY));
		recruitment.createIfMissing(club.get(), actor, department.get(), "Tuyển thành viên mùa thu",
			clock.dayAt(-3, 8), clock.dayAt(11, 23), judges);
		recruitment.createIfMissing(club.get(), actor, department.get(), "Tuyển cộng tác viên sự kiện",
			clock.dayAt(20, 8), clock.dayAt(34, 23), judges);
		recruitment.createIfMissing(club.get(), actor, department.get(), "Tuyển thành viên mùa xuân",
			clock.dayAt(-75, 8), clock.dayAt(-60, 23), judges);
	}
}
