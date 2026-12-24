package com.clubee.server.seed;

import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationProvisioning;
import com.clubee.server.modules.notification.api.NotificationProvisioning.RecipientSeed;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class NotificationSeeder {

	private static final Logger log = LoggerFactory.getLogger(NotificationSeeder.class);

	private final NotificationProvisioning notificationProvisioning;

	private final SeedClock clock;

	public NotificationSeeder(NotificationProvisioning notificationProvisioning, SeedClock clock) {
		this.notificationProvisioning = notificationProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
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
		UUID tu = context.account(SeedKeys.EMAIL_TU);

		Instant readEarlier = clock.dayAt(-1, 9);

		// 1. Thông báo thủ công toàn CLB (đã ghim)
		notificationProvisioning.addManualAnnouncementIfMissing(
			new Notice(guitarId, NotificationCategory.ANNOUNCEMENT,
				"Lịch tổng duyệt Đêm nhạc Mùa Đông & lưu ý mang theo nhạc cụ",
				"Mọi thành viên tham gia biểu diễn và BTC có mặt đúng 17:30 thứ Bảy tuần này tại Hội trường A để tổng duyệt âm thanh.",
				context.findEvent(SeedKeys.EVENT_WINTER)
					.map(id -> new NotificationTarget(NotificationTargetType.EVENT, guitarId, id.toString()))
					.orElse(null),
				anh),
			AnnouncementAudienceKind.CLUB, guitarId, "Toàn thể CLB", anh, clock.dayAt(-2, 10),
			List.of(
				new RecipientSeed(anh, readEarlier),
				new RecipientSeed(bao, readEarlier),
				new RecipientSeed(ha, null),
				new RecipientSeed(huy, readEarlier),
				new RecipientSeed(mai, null),
				new RecipientSeed(linh, readEarlier),
				new RecipientSeed(longId, null),
				new RecipientSeed(vy, null),
				new RecipientSeed(nam, null)));

		// 2. Thông báo thủ công theo Ban Truyền thông
		context.findDepartment(SeedKeys.DEPT_MEDIA).ifPresent(mediaDept ->
			notificationProvisioning.addManualAnnouncementIfMissing(
				new Notice(guitarId, NotificationCategory.ANNOUNCEMENT,
					"Ban Truyền thông chốt deadline ấn phẩm đếm ngược",
					"Các bạn kiểm tra lại danh sách việc trong tiểu ban Truyền thông và nộp bản thiết kế trước 18:00 thứ Sáu.",
					null, linh),
				AnnouncementAudienceKind.DEPARTMENT, mediaDept, "Ban Truyền thông", null, null,
				List.of(
					new RecipientSeed(linh, readEarlier),
					new RecipientSeed(ha, null),
					new RecipientSeed(vy, null))));

		// 3. Thông báo hệ thống: giao việc cho ha.le
		context.findTask(SeedKeys.TASK_POSTER).ifPresent(taskId ->
			notificationProvisioning.addSystemNotificationIfMissing(
				new Notice(guitarId, NotificationCategory.TASK,
					"Bạn được giao công việc mới: Thiết kế poster Đêm nhạc Mùa Đông 2026",
					"Đặng Khánh Linh vừa giao cho bạn công việc mức Khẩn cấp, hạn nộp sau 4 ngày.",
					new NotificationTarget(NotificationTargetType.TASK, guitarId, taskId.toString()),
					linh),
				List.of(new RecipientSeed(ha, null), new RecipientSeed(vy, readEarlier))));

		// 4. Thông báo hệ thống: nhắc xác nhận lại sự kiện dời lịch cho ha.le
		context.findEvent(SeedKeys.EVENT_EXCHANGE).ifPresent(exchangeId ->
			notificationProvisioning.addSystemNotificationIfMissing(
				new Notice(guitarId, NotificationCategory.EVENT,
					"Sự kiện Giao lưu các CLB Âm nhạc liên trường thay đổi lịch",
					"Vui lòng xác nhận lại đăng ký tham dự của bạn trước hạn để giữ chỗ.",
					new NotificationTarget(NotificationTargetType.EVENT, guitarId, exchangeId.toString()),
					huy),
				List.of(new RecipientSeed(ha, null), new RecipientSeed(bao, readEarlier))));

		// 5. Thông báo hệ thống: đề xuất chi chờ duyệt cho Chủ nhiệm & Thủ quỹ
		notificationProvisioning.addSystemNotificationIfMissing(
			new Notice(guitarId, NotificationCategory.FINANCE,
				"Có đề xuất khoản chi mới chờ duyệt",
				"Bùi Đức Long vừa đề xuất khoản chi 1.200.000đ mua dây cáp âm thanh chống nhiễu.",
				new NotificationTarget(NotificationTargetType.FINANCE, guitarId, null),
				longId),
			List.of(new RecipientSeed(anh, null), new RecipientSeed(mai, null)));

		// 6. Thông báo hệ thống: nhắc đóng quỹ HK1
		notificationProvisioning.addSystemNotificationIfMissing(
			new Notice(guitarId, NotificationCategory.FINANCE,
				"Nhắc hạn đóng Quỹ sinh hoạt Học kỳ I năm học 2026–2027",
				"Đợt đóng quỹ hiện vẫn còn số dư chưa hoàn tất. Vui lòng kiểm tra mục Quỹ cá nhân.",
				new NotificationTarget(NotificationTargetType.DUES, guitarId, null),
				mai),
			List.of(new RecipientSeed(ha, null), new RecipientSeed(longId, null), new RecipientSeed(nam, null)));

		// 7. Thông báo hệ thống: lời mời đồng tổ chức gửi tới Chủ nhiệm CLB Tiếng Anh
		context.findClub(SeedKeys.CLUB_ENGLISH).ifPresent(englishId ->
			context.findEvent(SeedKeys.EVENT_EXCHANGE).ifPresent(exchangeId ->
				notificationProvisioning.addSystemNotificationIfMissing(
					new Notice(englishId, NotificationCategory.EVENT,
						"CLB Guitar Sinh viên mời đồng tổ chức sự kiện",
						"Bạn nhận được lời mời đồng tổ chức Giao lưu các CLB Âm nhạc liên trường.",
						new NotificationTarget(NotificationTargetType.EVENT, guitarId, exchangeId.toString()),
						anh),
					List.of(new RecipientSeed(tu, null)))));

		// 8. Tùy chọn thông báo mẫu cho ha.le & anh.nguyen
		notificationProvisioning.seedPreferenceIfMissing(ha, Map.of(
			"TASK", Map.of("email", true, "push", true),
			"EVENT", Map.of("email", true, "push", true),
			"SESSION", Map.of("email", false, "push", true),
			"FINANCE", Map.of("email", true, "push", false),
			"ANNOUNCEMENT", Map.of("email", true, "push", true)));
		notificationProvisioning.seedPreferenceIfMissing(anh, Map.of(
			"FINANCE", Map.of("email", true, "push", true),
			"EVENT", Map.of("email", true, "push", true),
			"POSITION", Map.of("email", true, "push", true)));

		log.info("Seed thông báo và tùy chọn kênh hoàn tất");
	}

}
