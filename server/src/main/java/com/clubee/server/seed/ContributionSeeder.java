package com.clubee.server.seed;

import com.clubee.server.modules.contribution.api.ContributionProvisioning;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class ContributionSeeder {

	private static final Logger log = LoggerFactory.getLogger(ContributionSeeder.class);

	private final ContributionProvisioning contributionProvisioning;

	private final SeedClock clock;

	public ContributionSeeder(ContributionProvisioning contributionProvisioning, SeedClock clock) {
		this.contributionProvisioning = contributionProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarContributions(context);
		seedEnglishContributions(context);
		log.info("Seed quy tắc và bản ghi điểm đóng góp hoàn tất");
	}

	private void seedGuitarContributions(SeedContext context) {
		UUID guitarId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		if (guitarId == null) {
			return;
		}
		UUID anh = context.account(SeedKeys.EMAIL_ANH);
		UUID bao = context.account(SeedKeys.EMAIL_BAO);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID huy = context.account(SeedKeys.EMAIL_HUY);
		UUID mai = context.account(SeedKeys.EMAIL_MAI);
		UUID linh = context.account(SeedKeys.EMAIL_LINH);
		UUID longId = context.account(SeedKeys.EMAIL_LONG);
		UUID vy = context.account(SeedKeys.EMAIL_VY);
		UUID nam = context.account(SeedKeys.EMAIL_NAM);
		UUID kiet = context.account(SeedKeys.EMAIL_KIET);
		UUID son = context.account(SeedKeys.EMAIL_SON);

		// 2 phiên bản quy tắc điểm (seq 1 cũ, seq 2 hiện hành)
		contributionProvisioning.ensureRuleSet(guitarId, 1, anh, clock.dayAt(-180, 8),
			4, 2, 0, -2, 8, -3, 15, 10, 6, 4);
		UUID activeRuleId = contributionProvisioning.ensureRuleSet(guitarId, 2, anh, clock.dayAt(-60, 8),
			5, 2, 0, -3, 10, -4, 20, 15, 8, 5);

		// Điểm từ điểm danh buổi sinh hoạt tuần 10 & tuần 11
		context.findSession(SeedKeys.SESSION_WEEKLY_PAST_1).ifPresent(s1 -> {
			LocalDate d = clock.day(-14);
			Instant at = clock.dayAt(-14, 20, 20);
			String label = "Sinh hoạt tuần 10 – Đệm hát Ballad cơ bản";
			for (UUID acc : new UUID[]{anh, bao, ha, huy, linh, longId, vy, nam, kiet, son}) {
				contributionProvisioning.addAutomaticIfMissing(guitarId, acc, "ATTENDANCE",
					ContributionRefType.SESSION, s1, d, label, "Có mặt đúng giờ", 5, activeRuleId, at);
			}
			contributionProvisioning.addAutomaticIfMissing(guitarId, mai, "ATTENDANCE",
				ContributionRefType.SESSION, s1, d, label, "Đi muộn", 2, activeRuleId, at);
		});

		context.findSession(SeedKeys.SESSION_WEEKLY_PAST_2).ifPresent(s2 -> {
			LocalDate d = clock.day(-7);
			Instant at = clock.dayAt(-7, 20, 45);
			String label = "Sinh hoạt tuần 11 – Ghép ban nhạc Acoustic";
			for (UUID acc : new UUID[]{anh, bao, huy, mai, linh, longId, nam, kiet}) {
				contributionProvisioning.addAutomaticIfMissing(guitarId, acc, "ATTENDANCE",
					ContributionRefType.SESSION, s2, d, label, "Có mặt đúng giờ", 5, activeRuleId, at);
			}
			contributionProvisioning.addAutomaticIfMissing(guitarId, ha, "ATTENDANCE",
				ContributionRefType.SESSION, s2, d, label, "Đi muộn", 2, activeRuleId, at);
		});

		// Điểm từ công việc hoàn thành (recap của ha.le)
		context.findTask(SeedKeys.TASK_RECAP).ifPresent(recapId -> contributionProvisioning.addAutomaticIfMissing(
			guitarId, ha, "TASK", ContributionRefType.TASK, recapId, null,
			"Biên tập ảnh & viết bài recap Đêm chào tân sinh viên", "Hoàn thành đúng hạn",
			10, activeRuleId, clock.dayAt(-21, 19, 5)));

		// Điểm vai trò sự kiện đã đóng (Đêm chào tân sinh viên)
		context.findEvent(SeedKeys.EVENT_WELCOME).ifPresent(welcomeId -> {
			Instant at = clock.dayAt(-22, 17, 10);
			String label = "Đêm chào tân sinh viên – Giai điệu đầu tiên";
			contributionProvisioning.addAutomaticIfMissing(guitarId, huy, "EVENT_ROLE",
				ContributionRefType.EVENT, welcomeId, null, label, "Trưởng BTC sự kiện", 20, activeRuleId, at);
			contributionProvisioning.addAutomaticIfMissing(guitarId, linh, "EVENT_ROLE",
				ContributionRefType.EVENT, welcomeId, null, label, "Trưởng tiểu ban Truyền thông", 15, activeRuleId, at);
			contributionProvisioning.addAutomaticIfMissing(guitarId, longId, "EVENT_ROLE",
				ContributionRefType.EVENT, welcomeId, null, label, "Trưởng tiểu ban Hậu cần", 15, activeRuleId, at);
			contributionProvisioning.addAutomaticIfMissing(guitarId, ha, "EVENT_ROLE",
				ContributionRefType.EVENT, welcomeId, null, label, "Thành viên BTC sự kiện", 8, activeRuleId, at);
			contributionProvisioning.addAutomaticIfMissing(guitarId, bao, "EVENT_ROLE",
				ContributionRefType.EVENT, welcomeId, null, label, "Thành viên BTC sự kiện", 8, activeRuleId, at);
		});

		// Điều chỉnh điểm thủ công (cả cộng thưởng và trừ điểm)
		contributionProvisioning.addManualIfMissing(guitarId, ha, 5,
			"Hỗ trợ quay và dựng video giới thiệu CLB rất nhiệt tình.", anh, clock.dayAt(-4, 15));
		contributionProvisioning.addManualIfMissing(guitarId, bao, 8,
			"Dẫn dắt buổi tập luyện mở rộng cho 15 tân sinh viên.", anh, clock.dayAt(-5, 16));
		contributionProvisioning.addManualIfMissing(guitarId, linh, 6,
			"Đạt hơn 5.000 lượt tiếp cận bài truyền thông Đêm nhạc Mùa Đông.", anh, clock.dayAt(-2, 18));
		contributionProvisioning.addManualIfMissing(guitarId, kiet, -3,
			"Trả đàn mượn quá hạn 2 ngày theo nhắc nhở của Ban Hậu cần.", anh, clock.dayAt(-1, 11));
	}

	private void seedEnglishContributions(SeedContext context) {
		UUID englishId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		if (englishId == null) {
			return;
		}
		UUID tu = context.account(SeedKeys.EMAIL_TU);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID ruleId = contributionProvisioning.ensureRuleSet(englishId, 1, tu, clock.dayAt(-90, 8),
			5, 2, 0, -2, 10, -3, 18, 12, 8, 5);
		context.findSession(SeedKeys.SESSION_EN_WEEKLY).ifPresent(sessionId -> {
			contributionProvisioning.addAutomaticIfMissing(englishId, ha, "ATTENDANCE",
				ContributionRefType.SESSION, sessionId, clock.day(-6),
				"English Speaking Meetup – Technology & Future", "Có mặt đúng giờ",
				5, ruleId, clock.dayAt(-6, 20, 45));
		});
	}

}
