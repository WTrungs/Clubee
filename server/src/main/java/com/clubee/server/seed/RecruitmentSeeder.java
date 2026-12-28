package com.clubee.server.seed;

import com.clubee.server.modules.recruitment.api.RecruitmentProvisioning;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Application;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Booking;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Card;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Criterion;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Decision;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Outcome;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Question;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Quota;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Result;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Review;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed.Slot;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class RecruitmentSeeder {

	private static final Logger log = LoggerFactory.getLogger(RecruitmentSeeder.class);

	private static final String WHY_GUITAR = "Vì sao bạn muốn tham gia CLB Guitar?";

	private static final String WHY_ENGLISH = "Vì sao bạn muốn tham gia CLB Tiếng Anh?";

	private static final String WHY_VOLUNTEER = "Vì sao bạn muốn tham gia Đội Tình nguyện Xanh?";

	private static final int RESPONSE_DAYS = 7;

	private final RecruitmentProvisioning recruitmentProvisioning;

	private final SeedClock clock;

	public RecruitmentSeeder(RecruitmentProvisioning recruitmentProvisioning, SeedClock clock) {
		this.recruitmentProvisioning = recruitmentProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		List<RecruitmentSeed> seeds = Stream.of(
				context.findClub(SeedKeys.CLUB_GUITAR).map(clubId -> guitarClosed(context, clubId)),
				context.findClub(SeedKeys.CLUB_GUITAR).map(clubId -> guitarOpen(context, clubId)),
				context.findClub(SeedKeys.CLUB_ENGLISH).map(clubId -> englishReviewing(context, clubId)),
				context.findClub(SeedKeys.CLUB_VOLUNTEER).map(clubId -> volunteerDecided(context, clubId)))
			.flatMap(Optional::stream)
			.toList();
		long created = seeds.stream().filter(recruitmentProvisioning::createIfMissing).count();
		log.info("Seed tuyển thành viên: tạo mới {} đợt tuyển", created);
	}

	private RecruitmentSeed guitarClosed(SeedContext context, UUID clubId) {
		UUID logistics = context.department(SeedKeys.DEPT_LOGISTICS);
		return new RecruitmentSeed(clubId, context.account(SeedKeys.EMAIL_ANH), clock.dayAt(-398, 20),
			"Tuyển thành viên học kỳ 1 năm học 2025–2026", "Đợt tuyển đầu năm học trước.",
			clock.dayAt(-395, 8), clock.dayAt(-380, 22),
			List.of(new Quota(logistics, 3)), List.of("Lọc đơn", "Phỏng vấn"), List.of(new Question(WHY_GUITAR, true)),
			List.of(), List.of(), List.of(),
			List.of(new Application(context.account(SeedKeys.EMAIL_DAT), List.of(logistics),
				List.of("Thích làm hậu cần cho các đêm nhạc."), clock.dayAt(-390, 20),
				List.of(new Review(70, "Có kinh nghiệm hậu cần ở lớp.", clock.dayAt(-379, 20)),
					new Review(null, "Chưa sắp xếp được lịch sinh hoạt cố định.", clock.dayAt(-377, 20))),
				null, List.of(), new Outcome(Decision.NOT_ADMITTED, null, null))),
			new Result(clock.dayAt(-375, 21), RESPONSE_DAYS, clock.dayAt(-367, 21), "Đợt tuyển đã đóng"));
	}

	private RecruitmentSeed guitarOpen(SeedContext context, UUID clubId) {
		UUID media = context.department(SeedKeys.DEPT_MEDIA);
		UUID music = context.department(SeedKeys.DEPT_MUSIC);
		UUID logistics = context.department(SeedKeys.DEPT_LOGISTICS);
		UUID linh = context.account(SeedKeys.EMAIL_LINH);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		return new RecruitmentSeed(clubId, context.account(SeedKeys.EMAIL_ANH), clock.dayAt(-8, 20),
			"Tuyển thành viên học kỳ 1 năm học 2026–2027",
			"CLB Guitar tìm bạn yêu âm nhạc. Bạn chưa cần biết đàn, vì ban Chuyên môn có lớp cho người mới; "
				+ "ban Truyền thông và ban Hậu cần cũng đang cần người.",
			clock.dayAt(-5, 8), clock.dayAt(10, 22),
			List.of(new Quota(media, 3), new Quota(music, 5), new Quota(logistics, 2)), List.of("Lọc đơn", "Phỏng vấn"),
			List.of(new Question(WHY_GUITAR, true), new Question("Bạn đã chơi nhạc cụ nào chưa? Kể ngắn gọn.", true),
				new Question("Bạn dành được bao nhiêu buổi mỗi tuần cho CLB?", false)),
			List.of(new Criterion("Cảm âm, giữ nhịp", 40), new Criterion("Thái độ, cam kết", 30),
				new Criterion("Làm việc nhóm", 30)),
			List.of(linh, ha),
			List.of(slot(12, 18, 60, "Phòng tập A2.101", 1, linh), slot(12, 19, 90, "Phòng tập A2.101", 3, linh, ha),
				slot(13, 18, 90, "Hội trường nhỏ B1", 2, ha)),
			List.of(
				new Application(context.account(SeedKeys.EMAIL_TU), List.of(music, media),
					List.of("Mình muốn học đệm hát cho CLB Tiếng Anh.", "Chơi ukulele 1 năm.", "2 buổi"),
					clock.dayAt(-4, 20), List.of(new Review(82, "Đơn rõ ràng, có nền tảng nhạc cụ.", clock.dayAt(-2, 21))),
					new Booking(0, clock.dayAt(-1, 8)),
					List.of(new Card(linh, 1, "", List.of(32, 24, 20), "Giữ nhịp tốt, cần luyện thêm đệm hát.",
							clock.dayAt(-1, 9)),
						new Card(ha, 1, "Bạn cùng phòng ký túc xá.", List.of(), "", clock.dayAt(-1, 10))),
					null),
				new Application(context.account(SeedKeys.EMAIL_DAT), List.of(logistics, music),
					List.of("Muốn quay lại CLB sau một thời gian nghỉ.", "Guitar 3 năm.", "3 buổi"), clock.dayAt(-2, 20),
					List.of(), null, List.of(), null)),
			null);
	}

	private RecruitmentSeed englishReviewing(SeedContext context, UUID clubId) {
		UUID content = context.department(SeedKeys.DEPT_EN_CONTENT);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		return new RecruitmentSeed(clubId, context.account(SeedKeys.EMAIL_TU), clock.dayAt(-24, 20),
			"Tuyển ban Nội dung đợt tháng này",
			"Ban Nội dung cần thêm người soạn chủ đề sinh hoạt và dẫn nhóm nói hằng tuần.",
			clock.dayAt(-21, 8), clock.dayAt(-7, 22),
			List.of(new Quota(content, 2)), List.of("Lọc đơn", "Phỏng vấn bằng tiếng Anh"),
			List.of(new Question(WHY_ENGLISH, true), new Question("Bạn tự đánh giá khả năng nói của mình thế nào?", true)),
			List.of(new Criterion("Phát âm, trôi chảy", 50), new Criterion("Ý tưởng nội dung", 50)), List.of(ha),
			List.of(slot(-4, 18, 120, "Phòng B2.05", 4, ha)),
			List.of(
				reviewed(context.account(SeedKeys.EMAIL_MAI), content, "Muốn luyện nói đều đặn mỗi tuần.",
					"Giao tiếp được, còn ngại nói trước đông người.", 16, 85, 88, ha),
				reviewed(context.account(SeedKeys.EMAIL_NAM), content, "Thích soạn trò chơi ngôn ngữ cho nhóm.",
					"Nói ổn các chủ đề quen thuộc.", 14, 80, 82, ha),
				reviewed(context.account(SeedKeys.EMAIL_KHOA), content, "Muốn tập dẫn chương trình bằng tiếng Anh.",
					"Phát âm khá, vốn từ còn ít.", 12, 75, 74, ha),
				new Application(context.account(SeedKeys.EMAIL_SON), List.of(content),
					List.of("Bạn bè rủ tham gia.", "Mới bắt đầu học."), clock.dayAt(-10, 20),
					List.of(new Review(null, "Chưa dự được buổi sinh hoạt tối thứ Năm.", clock.dayAt(-6, 21))), null,
					List.of(), null)),
			null);
	}

	private RecruitmentSeed volunteerDecided(SeedContext context, UUID clubId) {
		UUID field = context.department(SeedKeys.DEPT_VOL_FIELD);
		return new RecruitmentSeed(clubId, context.account(SeedKeys.EMAIL_TAM), clock.dayAt(-33, 20),
			"Tuyển tình nguyện viên chiến dịch mùa Xuân",
			"Chiến dịch trồng cây và dọn rác ven kênh cần thêm người đi hiện trường vào cuối tuần.",
			clock.dayAt(-30, 8), clock.dayAt(-10, 22),
			List.of(new Quota(field, 2)), List.of("Lọc đơn"),
			List.of(new Question(WHY_VOLUNTEER, true)), List.of(), List.of(), List.of(),
			List.of(
				decided(context.account(SeedKeys.EMAIL_VY), field, "Muốn góp sức cho môi trường quanh trường.", 26, 90,
					new Outcome(Decision.ADMITTED, field, null)),
				decided(context.account(SeedKeys.EMAIL_KIET), field, "Đã đi hai chiến dịch hè và muốn đi tiếp.", 25, 86,
					new Outcome(Decision.DECLINED, field, null)),
				decided(context.account(SeedKeys.EMAIL_THAO), field, "Rảnh cả ngày Chủ nhật và thích trồng cây.", 22, 80,
					new Outcome(Decision.RESERVE, field, 1)),
				decided(context.account(SeedKeys.EMAIL_TRAM), field, "Muốn quen thêm bạn mới qua hoạt động.", 20, 78,
					new Outcome(Decision.RESERVE, field, 2)),
				decided(context.account(SeedKeys.EMAIL_NGOC), field, "Muốn thử sức với việc ngoài trời.", 18, null,
					new Outcome(Decision.NOT_ADMITTED, null, null))),
			new Result(clock.dayAt(-3, 20), RESPONSE_DAYS, null, null));
	}

	private Application reviewed(UUID accountId, UUID department, String why, String level, int submittedDaysAgo, int screening,
		int interview, UUID judge) {
		return new Application(accountId, List.of(department), List.of(why, level), clock.dayAt(-submittedDaysAgo, 20),
			List.of(new Review(screening, "Đơn đầy đủ, trả lời đúng trọng tâm.", clock.dayAt(-6, 21)),
				new Review(interview, "Kết quả theo phiếu chấm.", clock.dayAt(-3, 21))),
			new Booking(0, clock.dayAt(-5, 9)),
			List.of(new Card(judge, 1, "", List.of(interview / 2, interview - interview / 2), "Tự tin, trả lời đủ ý.",
				clock.dayAt(-4, 21))),
			null);
	}

	private Application decided(UUID accountId, UUID department, String why, int submittedDaysAgo, Integer score, Outcome outcome) {
		String note = score == null ? "Trùng lịch học vào cuối tuần." : "Sắp xếp được lịch đi hiện trường.";
		return new Application(accountId, List.of(department), List.of(why), clock.dayAt(-submittedDaysAgo, 20),
			List.of(new Review(score, note, clock.dayAt(-6, 21))), null, List.of(), outcome);
	}

	private Slot slot(int day, int hour, int minutes, String location, int capacity, UUID... judges) {
		Instant startsAt = clock.dayAt(day, hour);
		return new Slot(1, startsAt, startsAt.plusSeconds(minutes * 60L), location, capacity, List.of(judges));
	}

}
