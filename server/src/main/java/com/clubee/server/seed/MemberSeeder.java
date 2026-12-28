package com.clubee.server.seed;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class MemberSeeder {

	private static final Logger log = LoggerFactory.getLogger(MemberSeeder.class);

	private static final int ON_LEAVE_DAYS = 20;

	private static final String ON_LEAVE_REASON = "Đi trao đổi sinh viên một học kỳ.";

	private static final int REVIEW_DAYS = 3;

	private static final int REQUEST_HOUR = 20;

	private static final Map<String, String> DEPARTMENT_NAMES = Map.of(SeedKeys.DEPT_MEDIA, "Truyền thông",
		SeedKeys.DEPT_LOGISTICS, "Hậu cần", SeedKeys.DEPT_MUSIC, "Chuyên môn", SeedKeys.DEPT_EXTERNAL, "Đối ngoại",
		SeedKeys.DEPT_DESIGN, "Thiết kế", SeedKeys.DEPT_EN_CONTENT, "Nội dung", SeedKeys.DEPT_VOL_FIELD, "Hiện trường");

	private static final Map<String, String> APPROVERS = Map.of(SeedKeys.CLUB_GUITAR, SeedKeys.EMAIL_ANH,
		SeedKeys.CLUB_ENGLISH, SeedKeys.EMAIL_TU, SeedKeys.CLUB_VOLUNTEER, SeedKeys.EMAIL_TAM);

	private static final Map<String, String> DISPLAY_TITLES = Map.of(
		SeedKeys.CLUB_GUITAR + SeedKeys.EMAIL_NAM, "Trưởng nhóm bè",
		SeedKeys.CLUB_GUITAR + SeedKeys.EMAIL_KIET, "Phụ trách nhạc cụ",
		SeedKeys.CLUB_GUITAR + SeedKeys.EMAIL_VY, "Biên tập fanpage");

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
			left(SeedKeys.EMAIL_PHUONG, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_MEDIA, 380, 250, MembershipExit.RESIGNED,
				"Xin rời để tập trung thực tập ở tỉnh khác."),
			left(SeedKeys.EMAIL_DAT, SeedKeys.CLUB_GUITAR, SeedKeys.DEPT_LOGISTICS, 350, 60, MembershipExit.REMOVED,
				"Vắng sinh hoạt nhiều buổi liên tiếp không báo."),
			pending(SeedKeys.EMAIL_QUAN, SeedKeys.CLUB_GUITAR, 2,
				"Mình tự học guitar được hai năm, muốn tập đệm hát cùng mọi người và góp sức cho các đêm nhạc."),
			pending(SeedKeys.EMAIL_PHUONG, SeedKeys.CLUB_GUITAR, 1,
				"Mình từng ở ban Truyền thông, nay đã về lại trường và muốn sinh hoạt tiếp."));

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
		MainDepartment department = spec.deptKey() == null ? null : context.findDepartment(spec.deptKey())
			.map(id -> new MainDepartment(id, DEPARTMENT_NAMES.get(spec.deptKey())))
			.orElse(null);
		boolean onLeave = spec.status() == MemberStatus.ON_LEAVE;
		membershipProvisioning.createIfMissing(new MembershipSeed(clubId, accountId, spec.status(),
			dayBefore(spec.joinedDaysAgo()), dayBefore(spec.leftDaysAgo()), department, requestedAt(spec),
			spec.introduction(), DISPLAY_TITLES.get(spec.clubKey() + spec.email()),
			onLeave ? clock.day(-ON_LEAVE_DAYS) : null, onLeave ? ON_LEAVE_REASON : null, spec.exitKind(),
			spec.leaveReason(), context.findAccount(APPROVERS.get(spec.clubKey())).orElse(null)));
		return 1;
	}

	private LocalDate dayBefore(Integer daysAgo) {
		return daysAgo == null ? null : clock.day(-daysAgo);
	}

	private Instant requestedAt(MemberSpec spec) {
		int daysAgo = spec.requestedDaysAgo() == null ? spec.joinedDaysAgo() + REVIEW_DAYS : spec.requestedDaysAgo();
		return clock.day(-daysAgo).atTime(REQUEST_HOUR, 0).atZone(ClockConfig.ZONE).toInstant();
	}

	private static MemberSpec current(String email, String clubKey, String deptKey, MemberStatus status,
		int joinedDaysAgo) {
		return new MemberSpec(email, clubKey, deptKey, status, joinedDaysAgo, null, null, null, null, null);
	}

	private static MemberSpec left(String email, String clubKey, String deptKey, int joinedDaysAgo, int leftDaysAgo,
		MembershipExit exitKind, String reason) {
		return new MemberSpec(email, clubKey, deptKey, MemberStatus.LEFT, joinedDaysAgo, leftDaysAgo, null, null,
			exitKind, reason);
	}

	private static MemberSpec pending(String email, String clubKey, int requestedDaysAgo, String introduction) {
		return new MemberSpec(email, clubKey, null, MemberStatus.PENDING, null, null, requestedDaysAgo, introduction,
			null, null);
	}

	private record MemberSpec(
		String email,
		String clubKey,
		String deptKey,
		MemberStatus status,
		Integer joinedDaysAgo,
		Integer leftDaysAgo,
		Integer requestedDaysAgo,
		String introduction,
		MembershipExit exitKind,
		String leaveReason) {
	}

}
