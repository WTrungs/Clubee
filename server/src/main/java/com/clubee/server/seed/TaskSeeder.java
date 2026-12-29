package com.clubee.server.seed;

import com.clubee.server.modules.task.api.TaskProvisioning;
import com.clubee.server.modules.task.api.TaskProvisioning.SeedTask;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class TaskSeeder {

	private static final Logger log = LoggerFactory.getLogger(TaskSeeder.class);

	private final TaskProvisioning taskProvisioning;

	private final SeedClock clock;

	public TaskSeeder(TaskProvisioning taskProvisioning, SeedClock clock) {
		this.taskProvisioning = taskProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarTasks(context);
		seedEnglishTasks(context);
		log.info("Seed công việc, việc tiền đề, cộng tác viên, bình luận và quá hạn hoàn tất");
	}

	private void seedGuitarTasks(SeedContext context) {
		UUID guitarId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		if (guitarId == null) {
			return;
		}
		String guitarName = "CLB Guitar Sinh viên";
		UUID anh = context.account(SeedKeys.EMAIL_ANH);
		UUID bao = context.account(SeedKeys.EMAIL_BAO);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID huy = context.account(SeedKeys.EMAIL_HUY);
		UUID mai = context.account(SeedKeys.EMAIL_MAI);
		UUID linh = context.account(SeedKeys.EMAIL_LINH);
		UUID longId = context.account(SeedKeys.EMAIL_LONG);
		UUID vy = context.account(SeedKeys.EMAIL_VY);
		UUID nam = context.account(SeedKeys.EMAIL_NAM);
		UUID tram = context.account(SeedKeys.EMAIL_TRAM);
		UUID kiet = context.account(SeedKeys.EMAIL_KIET);
		UUID khoa = context.account(SeedKeys.EMAIL_KHOA);
		UUID son = context.account(SeedKeys.EMAIL_SON);
		UUID hieu = context.account(SeedKeys.EMAIL_HIEU);

		UUID winterId = context.findEvent(SeedKeys.EVENT_WINTER).orElse(null);
		UUID scMedia = context.findSubcommittee(SeedKeys.SC_WINTER_MEDIA).orElse(null);
		UUID scLogistics = context.findSubcommittee(SeedKeys.SC_WINTER_LOGISTICS).orElse(null);
		UUID scProgram = context.findSubcommittee(SeedKeys.SC_WINTER_PROGRAM).orElse(null);
		UUID welcomeId = context.findEvent(SeedKeys.EVENT_WELCOME).orElse(null);

		// 1. DONE (đúng hạn) — tiền đề của Poster
		UUID keyVisualId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, scMedia != null ? "SUBCOMMITTEE" : "CLUB", scMedia,
			"Chốt bộ nhận diện & Key Visual Đêm nhạc Mùa Đông",
			"Thống nhất bảng màu, typography và ảnh nền chủ đạo cho toàn bộ ấn phẩm Đêm nhạc Mùa Đông 2026.",
			linh, hieu, clock.dayAt(-11, 9), clock.dayAt(-6, 18), "HIGH", "DONE",
			"Đã xuất bộ file nguồn AI/PNG kèm hướng dẫn màu sắc.", clock.dayAt(-7, 16),
			"Thiết kế rất đồng nhất và sắc nét, cảm ơn bạn!", clock.dayAt(-7, 19), null, clock.dayAt(-11, 8)));
		taskProvisioning.addCollaboratorsIfMissing(keyVisualId, List.of(ha, vy));

		// 2. IN_PROGRESS (ha.le là chủ việc -> để test nộp việc trên Mobile & Web!)
		UUID posterId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, scMedia != null ? "SUBCOMMITTEE" : "CLUB", scMedia,
			"Thiết kế poster Đêm nhạc Mùa Đông 2026",
			"Thiết kế poster dọc A2, ảnh bìa Facebook và khung avatar đếm ngược dựa trên Key Visual đã chốt.",
			linh, ha, clock.dayAt(-5, 9), clock.dayAt(4, 18), "URGENT", "IN_PROGRESS",
			null, null, null, null, null, clock.dayAt(-5, 8)));
		context.putTask(SeedKeys.TASK_POSTER, posterId);
		taskProvisioning.addPrerequisiteIfMissing(posterId, keyVisualId);
		taskProvisioning.addCollaboratorsIfMissing(posterId, List.of(vy, hieu));
		taskProvisioning.addCommentIfMissing(posterId, linh,
			"Nhớ chừa lề dưới để chèn logo nhà tài trợ và CLB Tiếng Anh đồng tổ chức nhé.", null, null);
		taskProvisioning.addCommentIfMissing(posterId, ha,
			"Mình đã lên xong bố cục bản nháp 1, tối nay xuất preview gửi mọi người góp ý.", null, null);
		taskProvisioning.addCommentIfMissing(posterId, vy,
			"Bình luận nháp sai kích thước cũ — đã ẩn cho gọn luồng trao đổi.", linh, clock.dayAt(-2, 15));

		// 3. ASSIGNED (phụ thuộc vào Poster -> chuỗi 3 bước trên Timeline!)
		UUID backdropId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, scLogistics != null ? "SUBCOMMITTEE" : "CLUB", scLogistics,
			"In ấn backdrop, standee & thẻ BTC",
			"Liên hệ nhà in xuất bạt backdrop 4x2.5m, 2 standee đứng và 25 thẻ đeo Ban tổ chức sau khi có file poster cuối.",
			longId, khoa, clock.dayAt(5, 8), clock.dayAt(11, 17), "HIGH", "ASSIGNED",
			null, null, null, null, null, clock.dayAt(-4, 10)));
		taskProvisioning.addPrerequisiteIfMissing(backdropId, posterId);
		taskProvisioning.addCollaboratorsIfMissing(backdropId, List.of(tram));

		// 4. PENDING_REVIEW (chờ Trưởng BTC nghiệm thu)
		UUID soundId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, scLogistics != null ? "SUBCOMMITTEE" : "CLUB", scLogistics,
			"Khảo sát & đặt thuê dàn âm thanh Hội trường A",
			"Kiểm tra danh sách mixer, micro không dây, DI box cho guitar acoustic và gửi báo giá chi tiết.",
			bao, longId, clock.dayAt(-8, 9), clock.dayAt(3, 18), "HIGH", "PENDING_REVIEW",
			"Đã khảo sát xong hội trường và nhận 2 báo giá, chọn gói 3.200.000đ gồm kỹ thuật viên trực.",
			clock.dayAt(-1, 15), null, null, null, clock.dayAt(-8, 8)));
		context.putTask(SeedKeys.TASK_SOUND, soundId);
		taskProvisioning.addCollaboratorsIfMissing(soundId, List.of(khoa, ha));
		taskProvisioning.addCommentIfMissing(soundId, ha,
			"Mình đã gửi thêm danh sách 4 dây jack dự phòng cần mượn từ kho CLB.", null, null);

		// 5. IN_PROGRESS — QUÁ HẠN (để test badge quá hạn + TaskOverdueRecord!)
		UUID sponsorId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, winterId != null ? "EVENT" : "CLUB", winterId,
			"Chốt danh sách khách mời & nhà tài trợ đồng hành",
			"Gửi thư mời chính thức tới đại diện Đoàn trường, 2 nhà tài trợ dụng cụ âm nhạc và xác nhận số chỗ ngồi VIP.",
			anh, son, clock.dayAt(-10, 9), clock.dayAt(-2, 18), "URGENT", "IN_PROGRESS",
			null, null, null, null, null, clock.dayAt(-10, 8)));
		context.putTask(SeedKeys.TASK_SPONSOR, sponsorId);
		taskProvisioning.addCollaboratorsIfMissing(sponsorId, List.of(huy));
		taskProvisioning.addOverdueRecordIfMissing(sponsorId, clock.dayAt(-2, 18), clock.dayAt(-1, 8));

		// 6. IN_PROGRESS — Kịch bản chương trình
		UUID stageId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, scProgram != null ? "SUBCOMMITTEE" : "CLUB", scProgram,
			"Hoàn thiện kịch bản dẫn chương trình & thứ tự tiết mục",
			"Sắp xếp 14 tiết mục theo mạch cảm xúc, chèn phần giao lưu song ngữ cùng CLB Tiếng Anh.",
			bao, nam, clock.dayAt(-6, 9), clock.dayAt(6, 20), "MEDIUM", "IN_PROGRESS",
			null, null, null, null, null, clock.dayAt(-6, 8)));
		context.putTask(SeedKeys.TASK_STAGE, stageId);
		taskProvisioning.addCollaboratorsIfMissing(stageId, List.of(kiet, ha));

		// 7. ASSIGNED cho ha.le (scope CLUB)
		taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, "CLUB", null,
			"Viết bài truyền thông đếm ngược 7 ngày Đêm nhạc",
			"Chuẩn bị 3 bài viết ngắn giới thiệu các tiết mục nổi bật và hướng dẫn check-in bằng mã QR.",
			linh, ha, clock.dayAt(1, 9), clock.dayAt(6, 18), "MEDIUM", "ASSIGNED",
			null, null, null, null, null, clock.dayAt(-1, 10)));

		// 8. DONE đúng hạn (ha.le — để lên điểm đóng góp & báo cáo cá nhân!)
		UUID recapId = taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, welcomeId != null ? "EVENT" : "CLUB", welcomeId,
			"Biên tập ảnh & viết bài recap Đêm chào tân sinh viên",
			"Chọn lọc 40 ảnh đẹp, chỉnh màu đồng bộ và đăng album recap lên fanpage CLB.",
			linh, ha, clock.dayAt(-24, 9), clock.dayAt(-20, 18), "MEDIUM", "DONE",
			"Đã đăng album 45 ảnh và bài cảm ơn tân sinh viên.", clock.dayAt(-21, 14),
			"Bài viết tự nhiên, ảnh đẹp và đúng hạn!", clock.dayAt(-21, 19), null, clock.dayAt(-24, 8)));
		context.putTask(SeedKeys.TASK_RECAP, recapId);

		// 9. DONE trễ hạn (để báo cáo có cả chỉ số Hoàn thành trễ hạn)
		taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, "CLUB", null,
			"Kiểm kê toàn bộ dây đàn, capo & thiết bị kho CLB",
			"Đối chiếu số lượng tài sản thực tế, phân loại đồ tốt/hỏng và cập nhật sổ theo dõi.",
			anh, longId, clock.dayAt(-18, 9), clock.dayAt(-14, 18), "MEDIUM", "DONE",
			"Đã kiểm kê đủ 8 danh mục và báo cáo sự cố 1 micro hỏng.", clock.dayAt(-12, 16),
			"Đã ghi nhận số liệu kiểm kê đầy đủ.", clock.dayAt(-12, 19), null, clock.dayAt(-18, 8)));

		// 10. DONE đúng hạn (mai.vo)
		taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, "CLUB", null,
			"Tổng hợp bảng dự trù kinh phí quý IV",
			"Lập dự toán thu chi cho Đêm nhạc Mùa Đông, mua dây đàn và quỹ sinh hoạt định kỳ.",
			anh, mai, clock.dayAt(-15, 9), clock.dayAt(-10, 18), "HIGH", "DONE",
			"Đã gửi bảng dự trù chi tiết theo từng hạng mục.", clock.dayAt(-11, 15),
			"Dự trù hợp lý, thống nhất triển khai.", clock.dayAt(-11, 18), null, clock.dayAt(-15, 8)));

		// 11. CANCELLED (đủ trạng thái)
		taskProvisioning.createTaskIfMissing(new SeedTask(
			guitarId, guitarName, "CLUB", null,
			"Thuê màn hình LED ngoài trời cho đêm nhạc",
			"Khảo sát phương án thuê màn hình LED 12m2.",
			bao, khoa, clock.dayAt(-9, 9), clock.dayAt(-3, 18), "LOW", "CANCELLED",
			null, null, null, null, "Chuyển địa điểm vào Hội trường A đã có sẵn máy chiếu nên không cần thuê LED.",
			clock.dayAt(-9, 8)));
	}

	private void seedEnglishTasks(SeedContext context) {
		UUID englishId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		if (englishId == null) {
			return;
		}
		UUID tu = context.account(SeedKeys.EMAIL_TU);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID speakingId = context.findEvent(SeedKeys.EVENT_SPEAKING).orElse(null);

		taskProvisioning.createTaskIfMissing(new SeedTask(
			englishId, "CLB Tiếng Anh Giao tiếp", speakingId != null ? "EVENT" : "CLUB", speakingId,
			"Soạn bộ câu hỏi phản biện vòng Chung kết Hùng biện",
			"Xây dựng 12 câu hỏi tình huống tiếng Anh kèm tiêu chí chấm điểm cho Ban giám khảo.",
			tu, ha, clock.dayAt(-4, 9), clock.dayAt(8, 18), "HIGH", "IN_PROGRESS",
			null, null, null, null, null, clock.dayAt(-4, 8)));
	}

}
