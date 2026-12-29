package com.clubee.server.seed;

import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class OrgSeeder {

	private static final Logger log = LoggerFactory.getLogger(OrgSeeder.class);

	private final OrgProvisioning orgProvisioning;

	private final SeedClock clock;

	public OrgSeeder(OrgProvisioning orgProvisioning, SeedClock clock) {
		this.orgProvisioning = orgProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarOrg(context);
		seedEnglishOrg(context);
		seedVolunteerOrg(context);
		log.info("Seed cơ cấu chức vụ, role tự tạo và nhóm quyền hoàn tất");
	}

	private void seedGuitarOrg(SeedContext context) {
		UUID clubId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		UUID term2026 = context.findTerm(SeedKeys.TERM_GUITAR_2026).orElse(null);
		UUID term2025 = context.findTerm(SeedKeys.TERM_GUITAR_2025).orElse(null);
		if (clubId == null || term2026 == null) {
			return;
		}
		UUID anhId = context.account(SeedKeys.EMAIL_ANH);
		LocalDate start2026 = clock.day(-64);
		LocalDate end2026 = clock.day(300);

		orgProvisioning.alignFounderPosition(clubId, anhId, term2026, start2026, end2026);
		seedPermissionGroups(clubId, anhId);

		UUID secretaryRoleId = orgProvisioning.createCustomRoleIfMissing(clubId, "Thư ký", 4, "CLUB", "violet",
			List.of("NOT-01", "NOT-02", "DOC-01", "DOC-02", "DOC-03", "CLB-04", "CLB-05", "CLB-06"), anhId);
		context.putCustomRole(SeedKeys.ROLE_SECRETARY, secretaryRoleId);

		assign(clubId, context.account(SeedKeys.EMAIL_HUY), PositionRole.VICE_PRESIDENT, null, clubId, term2026,
			start2026, end2026, anhId, null, null, null);
		assign(clubId, context.account(SeedKeys.EMAIL_MAI), PositionRole.TREASURER, null, clubId, term2026,
			start2026, end2026, anhId, null, null, null);
		assign(clubId, context.account(SeedKeys.EMAIL_LINH), PositionRole.DEPARTMENT_HEAD, null,
			context.department(SeedKeys.DEPT_MEDIA), term2026, start2026, end2026, anhId, null, null, null);
		assign(clubId, context.account(SeedKeys.EMAIL_LONG), PositionRole.DEPARTMENT_HEAD, null,
			context.department(SeedKeys.DEPT_LOGISTICS), term2026, start2026, end2026, anhId, null, null, null);
		assign(clubId, context.account(SeedKeys.EMAIL_SON), PositionRole.DEPARTMENT_HEAD, null,
			context.department(SeedKeys.DEPT_EXTERNAL), term2026, start2026, end2026, anhId, null, null, null);
		assign(clubId, context.account(SeedKeys.EMAIL_VY), PositionRole.CUSTOM, secretaryRoleId, clubId, term2026,
			start2026, end2026, anhId, null, null, null);

		if (term2025 != null) {
			LocalDate end2025 = clock.day(-65);
			UUID mediaDept = context.department(SeedKeys.DEPT_MEDIA);
			UUID logisticsDept = context.department(SeedKeys.DEPT_LOGISTICS);

			assign(clubId, anhId, PositionRole.PRESIDENT, null, clubId, term2025,
				clock.day(-400), end2025, anhId, null, null, null);
			assign(clubId, context.account(SeedKeys.EMAIL_HUY), PositionRole.VICE_PRESIDENT, null, clubId, term2025,
				clock.day(-349), end2025, anhId, null, null, null);
			assign(clubId, context.account(SeedKeys.EMAIL_MAI), PositionRole.TREASURER, null, clubId, term2025,
				clock.day(-332), end2025, anhId, null, null, null);
			assign(clubId, context.account(SeedKeys.EMAIL_LINH), PositionRole.DEPARTMENT_HEAD, null, mediaDept, term2025,
				clock.day(-315), end2025, anhId, null, null, null);
			assign(clubId, context.account(SeedKeys.EMAIL_PHUONG), PositionRole.DEPARTMENT_VICE_HEAD, null, mediaDept,
				term2025, clock.day(-380), end2025, anhId, clock.day(-251), clock.dayAt(-250, 10), "Rời CLB.");
			assign(clubId, context.account(SeedKeys.EMAIL_DAT), PositionRole.DEPARTMENT_HEAD, null, logisticsDept,
				term2025, clock.day(-350), end2025, anhId, null, null, null);
			assign(clubId, context.account(SeedKeys.EMAIL_LONG), PositionRole.DEPARTMENT_VICE_HEAD, null, logisticsDept,
				term2025, clock.day(-298), end2025, anhId, clock.day(-201), clock.dayAt(-200, 9),
				"Xin thôi chức để tập trung thi cuối kỳ.");
		}
	}

	private void seedEnglishOrg(SeedContext context) {
		UUID clubId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		UUID termId = context.findTerm(SeedKeys.TERM_ENGLISH_2026).orElse(null);
		if (clubId == null || termId == null) {
			return;
		}
		UUID tuId = context.account(SeedKeys.EMAIL_TU);
		LocalDate start = clock.day(-300);
		LocalDate end = clock.day(57);
		orgProvisioning.alignFounderPosition(clubId, tuId, termId, start, end);
		seedPermissionGroups(clubId, tuId);
		assign(clubId, context.account(SeedKeys.EMAIL_HA), PositionRole.DEPARTMENT_HEAD, null,
			context.department(SeedKeys.DEPT_EN_CONTENT), termId, clock.day(-200), end, tuId, null, null, null);
	}

	private void seedVolunteerOrg(SeedContext context) {
		UUID clubId = context.findClub(SeedKeys.CLUB_VOLUNTEER).orElse(null);
		UUID termId = context.findTerm(SeedKeys.TERM_VOLUNTEER_2025).orElse(null);
		if (clubId == null || termId == null) {
			return;
		}
		UUID tamId = context.account(SeedKeys.EMAIL_TAM);
		orgProvisioning.alignFounderPosition(clubId, tamId, termId, clock.day(-400), clock.day(330));
		seedPermissionGroups(clubId, tamId);
	}

	private void seedPermissionGroups(UUID clubId, UUID actorId) {
		orgProvisioning.createPermissionGroupIfMissing(clubId, "Quản lý thành viên",
			List.of("MEM-02", "MEM-03", "MEM-05", "MEM-06", "MEM-07", "MEM-09", "MEM-10", "MEM-11"), actorId);
		orgProvisioning.createPermissionGroupIfMissing(clubId, "Truyền thông",
			List.of("NOT-01", "NOT-02", "CLB-04", "CLB-05", "CLB-06", "CLB-07"), actorId);
		orgProvisioning.createPermissionGroupIfMissing(clubId, "Tài chính cơ bản",
			List.of("FIN-01", "FIN-07", "FIN-13", "FIN-14", "FIN-15"), actorId);
	}

	private void assign(UUID clubId, UUID accountId, PositionRole templateRole, UUID customRoleId, UUID scopeId,
		UUID termId, LocalDate startOn, LocalDate endOn, UUID assignedBy, LocalDate revokedOn, Instant revokedAt,
		String revokeReason) {
		orgProvisioning.assignStandingPositionIfMissing(clubId, accountId, templateRole, customRoleId, scopeId, termId,
			startOn, endOn, assignedBy, revokedOn, revokedAt, revokeReason);
	}

}
