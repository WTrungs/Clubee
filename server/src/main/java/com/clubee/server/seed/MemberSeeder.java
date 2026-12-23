package com.clubee.server.seed;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class MemberSeeder {

	private static final Logger log = LoggerFactory.getLogger(MemberSeeder.class);

	private final MembershipProvisioning membershipProvisioning;

	private final SeedClock clock;

	public MemberSeeder(MembershipProvisioning membershipProvisioning, SeedClock clock) {
		this.membershipProvisioning = membershipProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		List<MemberSpec> guitarCurrent = List.of(
			current(SeedKeys.EMAIL_ANH, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MUSIC, MemberStatus.ACTIVE, 400),
			current(SeedKeys.EMAIL_BAO, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MUSIC, MemberStatus.ACTIVE, 383),
			current(SeedKeys.EMAIL_HA, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MEDIA, MemberStatus.ACTIVE, 366),
			current(SeedKeys.EMAIL_HUY, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MUSIC, MemberStatus.ACTIVE, 349),
			current(SeedKeys.EMAIL_MAI, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_LOGISTICS, MemberStatus.ACTIVE, 332),
			current(SeedKeys.EMAIL_LINH, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MEDIA, MemberStatus.ACTIVE, 315),
			current(SeedKeys.EMAIL_LONG, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_LOGISTICS, MemberStatus.ACTIVE, 298),
			current(SeedKeys.EMAIL_VY, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MEDIA, MemberStatus.ACTIVE, 281),
			current(SeedKeys.EMAIL_NAM, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MUSIC, MemberStatus.ACTIVE, 264),
			current(SeedKeys.EMAIL_TRAM, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_LOGISTICS, MemberStatus.PROBATION, 247),
			current(SeedKeys.EMAIL_KIET, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MUSIC, MemberStatus.ACTIVE, 230),
			current(SeedKeys.EMAIL_YEN, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MEDIA, MemberStatus.ON_LEAVE, 213),
			current(SeedKeys.EMAIL_KHOA, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_LOGISTICS, MemberStatus.ACTIVE, 196),
			current(SeedKeys.EMAIL_THAO, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MUSIC, MemberStatus.PROBATION, 179),
			current(SeedKeys.EMAIL_SON, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_EXTERNAL, MemberStatus.ACTIVE, 162),
			current(SeedKeys.EMAIL_NGOC, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_EXTERNAL, MemberStatus.PROBATION, 145),
			current(SeedKeys.EMAIL_HIEU, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_DESIGN, MemberStatus.ACTIVE, 128));

		List<MemberSpec> others = List.of(
			current(SeedKeys.EMAIL_TU, SeedKeys.CLUB_ENGLISH, SeedKeys.DEPT_EN_CONTENT, MemberStatus.ACTIVE, 300),
			current(SeedKeys.EMAIL_HA, SeedKeys.CLUB_ENGLISH, SeedKeys.DEPT_EN_CONTENT, MemberStatus.ACTIVE, 200),
			current(SeedKeys.EMAIL_BAO, SeedKeys.CLUB_ENGLISH, SeedKeys.DEPT_EN_CONTENT, MemberStatus.PROBATION, 20),
			current(SeedKeys.EMAIL_TAM, SeedKeys.CLUB_ENGLISH, SeedKeys.DEPT_EN_CONTENT, MemberStatus.ACTIVE, 280),
			current(SeedKeys.EMAIL_TAM, SeedKeys.CLUB_VOLUNTEER, SeedKeys.DEPT_VOL_FIELD, MemberStatus.ACTIVE, 500),
			current(SeedKeys.EMAIL_ANH, SeedKeys.CLUB_VOLUNTEER, SeedKeys.DEPT_VOL_FIELD, MemberStatus.ACTIVE, 150),
			current(SeedKeys.EMAIL_HIEU, SeedKeys.CLUB_VOLUNTEER, SeedKeys.DEPT_VOL_FIELD, MemberStatus.ACTIVE, 120),
			current(SeedKeys.EMAIL_QUAN, SeedKeys.CLUB_VOLUNTEER, SeedKeys.DEPT_VOL_FIELD, MemberStatus.ACTIVE, 90),
			new MemberSpec(SeedKeys.EMAIL_QUAN, SeedKeys.CLUB_GUITAR, null, MemberStatus.PENDING, null, null),
			new MemberSpec(SeedKeys.EMAIL_PHUONG, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MEDIA, MemberStatus.LEFT, 380, 250),
			new MemberSpec(SeedKeys.EMAIL_PHUONG, SeedKeys.CLUB_GUITAR, null, MemberStatus.PENDING, null, null),
			new MemberSpec(SeedKeys.EMAIL_DAT, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_LOGISTICS, MemberStatus.LEFT, 350, 60));

		int total = 0;
		for (MemberSpec spec : guitarCurrent) {
			total += apply(spec, context);
		}
		for (MemberSpec spec : others) {
			total += apply(spec, context);
		}
		log.info("Seed thành viên: {} tư cách thành viên sẵn sàng", total);
	}

	private int apply(MemberSpec spec, SeedContext context) {
		UUID clubId = context.findClub(spec.clubKey()).orElse(null);
		UUID accountId = context.findAccount(spec.email()).orElse(null);
		if (clubId == null || accountId == null) {
			return 0;
		}
		UUID deptId = spec.deptKey() == null ? null : context.findDepartment(spec.deptKey()).orElse(null);
		LocalDate joinedOn = spec.joinedDaysAgo() == null ? null : clock.day(-spec.joinedDaysAgo());
		LocalDate leftOn = spec.leftDaysAgo() == null ? null : clock.day(-spec.leftDaysAgo());
		membershipProvisioning.createIfMissing(clubId, accountId, spec.status(), joinedOn, leftOn, deptId);
		return 1;
	}

	private static MemberSpec current(String email, String clubKey, String deptKey, MemberStatus status,
		int joinedDaysAgo) {
		return new MemberSpec(email, clubKey, deptKey, status, joinedDaysAgo, null);
	}

	private record MemberSpec(
		String email,
		String clubKey,
		String deptKey,
		MemberStatus status,
		Integer joinedDaysAgo,
		Integer leftDaysAgo) {
	}

}
