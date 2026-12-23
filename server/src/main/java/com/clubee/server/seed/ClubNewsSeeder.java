package com.clubee.server.seed;

import com.clubee.server.modules.club.api.NewsProvisioning;
import com.clubee.server.modules.file.api.FileCategory;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class ClubNewsSeeder {

	private static final Logger log = LoggerFactory.getLogger(ClubNewsSeeder.class);

	private final NewsProvisioning newsProvisioning;

	private final SeedMediaLoader mediaLoader;

	private final SeedClock clock;

	public ClubNewsSeeder(NewsProvisioning newsProvisioning, SeedMediaLoader mediaLoader, SeedClock clock) {
		this.newsProvisioning = newsProvisioning;
		this.mediaLoader = mediaLoader;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		int created = 0;
		UUID guitarId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		if (guitarId != null) {
			UUID anhId = context.account(SeedKeys.EMAIL_ANH);
			UUID linhId = context.account(SeedKeys.EMAIL_LINH);
			UUID vyId = context.account(SeedKeys.EMAIL_VY);

			if (seedItem(guitarId, linhId,
				"Đêm nhạc Mùa Đông 2026 chính thức mở đăng ký giữ chỗ",
				"CLB Guitar Sinh viên trân trọng thông báo Đêm nhạc Acoustic Mùa Đông 2026 đã mở cổng đăng ký.\n\nChương trình gồm 14 tiết mục acoustic, fingerstyle và hát nhóm cùng các CLB bạn. Toàn bộ đóng góp tự nguyện tại đêm nhạc sẽ chuyển tới quỹ học bổng sinh viên vượt khó.",
				"PUBLISHED", -3, null, null, "events/winter.jpg")) {
				created++;
			}
			if (seedItem(guitarId, vyId,
				"Tổng kết Workshop Đệm hát Cơ bản & kế hoạch sinh hoạt tháng mới",
				"Buổi workshop đệm hát vừa qua thu hút hơn 45 bạn tham gia thực hành nhịp điệu và vòng hợp âm cơ bản.\n\nTài liệu sheet nhạc đã được lưu tại mục Tài liệu CLB để các bạn tiện ôn tập trước buổi sinh hoạt tuần này.",
				"PUBLISHED", -9, null, null, "events/workshop.jpg")) {
				created++;
			}
			if (seedItem(guitarId, linhId,
				"Mời cộng tác viên và thành viên tham gia tiểu ban Hậu cần – Truyền thông",
				"Để chuẩn bị cho chuỗi hoạt động cuối học kỳ, Ban tổ chức Đêm nhạc Mùa Đông mở đơn đăng ký tham gia các tiểu ban Hậu cần, Truyền thông và Chương trình.",
				"PUBLISHED", -14, null, null, null)) {
				created++;
			}
			if (seedItem(guitarId, linhId,
				"Dự thảo kế hoạch trại sáng tác acoustic đầu năm mới",
				"Bản nháp nội bộ dự kiến thời gian, địa điểm và kinh phí cho chuyến trại giao lưu acoustic 2 ngày 1 đêm. Đang chờ Ban chủ nhiệm góp ý trước khi công bố.",
				"DRAFT", null, null, null, null)) {
				created++;
			}
			if (seedItem(guitarId, vyId,
				"Thông báo dời lịch đêm Acoustic tháng 9 (đã hủy)",
				"Do điều kiện thời tiết không thuận lợi, đêm Acoustic tháng 9 đã được hủy và hoàn trả toàn bộ khoản thu trước đó.",
				"HIDDEN", -50, anhId, -44, null)) {
				created++;
			}
		}

		UUID englishId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		if (englishId != null) {
			UUID haId = context.account(SeedKeys.EMAIL_HA);
			if (seedItem(englishId, haId,
				"Cuộc thi Hùng biện Tiếng Anh 2026: chủ đề và thể lệ vòng sơ loại",
				"CLB Tiếng Anh Giao tiếp công bố bộ chủ đề hùng biện năm nay cùng khung chấm điểm chi tiết cho vòng sơ loại và chung kết.",
				"PUBLISHED", -5, null, null, "events/speaking.jpg")) {
				created++;
			}
		}
		log.info("Seed tin tức CLB: tạo mới {} bài", created);
	}

	private boolean seedItem(UUID clubId, UUID authorId, String title, String body, String status,
		Integer publishDaysOffset, UUID hiddenBy, Integer hiddenDaysOffset, String mediaPath) {
		if (newsProvisioning.exists(clubId, title)) {
			return false;
		}
		UUID imageId = mediaPath == null ? null
			: mediaLoader.uploadMedia(FileCategory.CLUB_NEWS_IMAGE, authorId, mediaPath).orElse(null);
		return newsProvisioning.createIfMissing(
			clubId,
			authorId,
			title,
			body,
			status,
			publishDaysOffset == null ? null : clock.dayAt(publishDaysOffset, 10),
			hiddenBy,
			hiddenDaysOffset == null ? null : clock.dayAt(hiddenDaysOffset, 16),
			imageId);
	}

}
