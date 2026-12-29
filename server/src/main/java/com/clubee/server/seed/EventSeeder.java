package com.clubee.server.seed;

import com.clubee.server.modules.event.api.EventProvisioning;
import com.clubee.server.modules.event.api.EventProvisioning.SeedEvent;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class EventSeeder {

	private static final Logger log = LoggerFactory.getLogger(EventSeeder.class);

	public static final String GUEST_REG_WELCOME = "guest-welcome-1";
	public static final String GUEST_REG_BUSKING = "guest-busking-1";

	private final EventProvisioning eventProvisioning;

	private final OrgProvisioning orgProvisioning;

	private final SeedMediaLoader mediaLoader;

	private final SeedClock clock;

	public EventSeeder(EventProvisioning eventProvisioning, OrgProvisioning orgProvisioning,
		SeedMediaLoader mediaLoader, SeedClock clock) {
		this.eventProvisioning = eventProvisioning;
		this.orgProvisioning = orgProvisioning;
		this.mediaLoader = mediaLoader;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarEvents(context);
		seedEnglishEvents(context);
		seedVolunteerEvents(context);
		log.info("Seed sự kiện, tiểu ban, nhân sự BTC, đăng ký và đồng tổ chức hoàn tất");
	}

	private void seedGuitarEvents(SeedContext context) {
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
		UUID thao = context.account(SeedKeys.EMAIL_THAO);
		UUID son = context.account(SeedKeys.EMAIL_SON);
		UUID ngoc = context.account(SeedKeys.EMAIL_NGOC);
		UUID hieu = context.account(SeedKeys.EMAIL_HIEU);
		UUID tu = context.account(SeedKeys.EMAIL_TU);

		// 1. REGISTRATION_OPEN (sự kiện chính, nhiều chỗ, mở đăng ký khách + BTC + co-host English)
		UUID winterId = seedEvent(context, SeedKeys.EVENT_WINTER, new SeedEvent(
			guitarId, guitarName, "Đêm nhạc Acoustic Mùa Đông 2026",
			"Đêm nhạc thường niên gây quỹ học bổng sinh viên với 14 tiết mục acoustic, fingerstyle và giao lưu cùng CLB Tiếng Anh Giao tiếp.",
			clock.dayAt(14, 18, 30), clock.dayAt(14, 21, 30), "OFFLINE", "Hội trường A – Cơ sở 1", null,
			120, clock.dayAt(13, 18, 0), true, true, "REGISTRATION_OPEN", anh, anh, bao, true, null),
			"events/winter.jpg", anh);
		assignEventRole(guitarId, bao, PositionRole.EVENT_LEAD, winterId, winterId, clock.day(-14), anh, null, null, null);

		UUID scLogistics = eventProvisioning.createSubcommitteeIfMissing(winterId, guitarId,
			"Hậu cần", "Chuẩn bị sân khấu, âm thanh, ánh sáng và điều phối nhạc cụ.", 6, longId);
		UUID scMedia = eventProvisioning.createSubcommitteeIfMissing(winterId, guitarId,
			"Truyền thông", "Thiết kế ấn phẩm, truyền thông fanpage, chụp ảnh và quay recap.", 5, linh);
		UUID scProgram = eventProvisioning.createSubcommitteeIfMissing(winterId, guitarId,
			"Chương trình", "Xây dựng kịch bản, tổng duyệt tiết mục và điều phối MC.", 5, nam);
		context.putSubcommittee(SeedKeys.SC_WINTER_LOGISTICS, scLogistics);
		context.putSubcommittee(SeedKeys.SC_WINTER_MEDIA, scMedia);
		context.putSubcommittee(SeedKeys.SC_WINTER_PROGRAM, scProgram);

		eventProvisioning.addStaffIfMissing(winterId, scLogistics, longId, "MEMBER", null, clock.dayAt(-12, 9));
		eventProvisioning.addStaffIfMissing(winterId, scLogistics, khoa, "MEMBER", null, clock.dayAt(-11, 10));
		eventProvisioning.addStaffIfMissing(winterId, scLogistics, tram, "MEMBER", null, clock.dayAt(-10, 14));
		eventProvisioning.addStaffIfMissing(winterId, scMedia, linh, "MEMBER", null, clock.dayAt(-12, 9));
		eventProvisioning.addStaffIfMissing(winterId, scMedia, ha, "MEMBER", null, clock.dayAt(-11, 11));
		eventProvisioning.addStaffIfMissing(winterId, scMedia, vy, "MEMBER", null, clock.dayAt(-11, 15));
		eventProvisioning.addStaffIfMissing(winterId, scMedia, hieu, "MEMBER", null, clock.dayAt(-10, 9));
		eventProvisioning.addStaffIfMissing(winterId, scProgram, nam, "MEMBER", null, clock.dayAt(-12, 9));
		eventProvisioning.addStaffIfMissing(winterId, scProgram, kiet, "MEMBER", null, clock.dayAt(-10, 16));
		eventProvisioning.addStaffIfMissing(winterId, scProgram, thao, "MEMBER", null, clock.dayAt(-9, 10));

		assignEventRole(guitarId, longId, PositionRole.SUBCOMMITTEE_LEAD, winterId, scLogistics, clock.day(-12), bao, null, null, null);
		assignEventRole(guitarId, linh, PositionRole.SUBCOMMITTEE_LEAD, winterId, scMedia, clock.day(-12), bao, null, null, null);
		assignEventRole(guitarId, nam, PositionRole.SUBCOMMITTEE_LEAD, winterId, scProgram, clock.day(-12), bao, null, null, null);

		// Co-host Guitar <-> English (ACCEPTED) + nhân sự co-host
		context.findClub(SeedKeys.CLUB_ENGLISH).ifPresent(englishId -> {
			eventProvisioning.addCoHostIfMissing(winterId, guitarId, englishId, "CLB Tiếng Anh Giao tiếp",
				"Mời CLB Tiếng Anh đồng tổ chức phần giao lưu song ngữ và tiết mục mở màn Đêm nhạc Mùa Đông.",
				anh, clock.dayAt(-12, 10), "ACCEPTED", tu, clock.dayAt(-11, 14),
				"CLB Tiếng Anh rất vui được đồng hành và cử 2 bạn hỗ trợ MC song ngữ.");
			eventProvisioning.addStaffIfMissing(winterId, scProgram, tu, "CO_HOST", englishId, clock.dayAt(-10, 18));
		});

		// Staff signup requests (PENDING, APPROVED, REJECTED)
		eventProvisioning.addStaffSignupIfMissing(winterId, scLogistics, ngoc,
			"Mình muốn hỗ trợ khâu đón khách và kiểm soát vé tại hội trường.", "PENDING", null, null, null);
		eventProvisioning.addStaffSignupIfMissing(winterId, scMedia, vy,
			"Mình có kinh nghiệm viết bài truyền thông và chụp ảnh sự kiện.", "APPROVED", bao, clock.dayAt(-11, 14), null);
		eventProvisioning.addStaffSignupIfMissing(winterId, scProgram, son,
			"Đăng ký hỗ trợ hậu đài chương trình.", "REJECTED", bao, clock.dayAt(-9, 16),
			"Tiểu ban Chương trình ưu tiên giữ bạn bên Đối ngoại để lo khách mời.");

		// Registrations on Winter (CONFIRMED + Guest + CANCELLED)
		eventProvisioning.addMemberRegistrationIfMissing(winterId, guitarId, anh, "CONFIRMED", clock.dayAt(-6, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(winterId, guitarId, mai, "CONFIRMED", clock.dayAt(-5, 11), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(winterId, guitarId, son, "CONFIRMED", clock.dayAt(-4, 15), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(winterId, guitarId, tu, "CONFIRMED", clock.dayAt(-3, 20), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(winterId, guitarId, ngoc, "CANCELLED", clock.dayAt(-6, 10), null, "SELF", clock.dayAt(-4, 9));
		eventProvisioning.addGuestRegistrationIfMissing(winterId, guitarId, "Nguyễn Hoàng Minh", "minh.guest@demo.test",
			"0911222333", "GSV-WIN-001", "CONFIRMED", clock.dayAt(-3, 14));
		eventProvisioning.addGuestRegistrationIfMissing(winterId, guitarId, "Trần Thảo Nhi", "nhi.guest@demo.test",
			"0911222444", "GSV-WIN-002", "CONFIRMED", clock.dayAt(-2, 16));

		// 2. REGISTRATION_OPEN đầy chỗ (capacity=2 -> waitlist demo cho Web & Mobile!)
		UUID workshopId = seedEvent(context, SeedKeys.EVENT_WORKSHOP, new SeedEvent(
			guitarId, guitarName, "Workshop Acoustic cuối tuần – Đệm hát nâng cao",
			"Thực hành kỹ thuật quạt chả, rải dây nâng cao và xử lý chuyển giọng trực tiếp cùng nhóm Chuyên môn.",
			clock.dayAt(7, 14, 0), clock.dayAt(7, 17, 0), "OFFLINE", "Phòng sinh hoạt B204", null,
			2, clock.dayAt(6, 20, 0), false, true, "REGISTRATION_OPEN", huy, anh, nam, false, null),
			"events/workshop.jpg", huy);
		assignEventRole(guitarId, nam, PositionRole.EVENT_LEAD, workshopId, workshopId, clock.day(-10), anh, null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(workshopId, guitarId, khoa, "CONFIRMED", clock.dayAt(-4, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(workshopId, guitarId, tram, "CONFIRMED", clock.dayAt(-4, 10), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(workshopId, guitarId, thao, "WAITLISTED", clock.dayAt(-3, 11), null, null, null);

		// 3. REGISTRATION_OPEN có RECONFIRM_PENDING (cho ha.le test xác nhận lại trên Mobile & Web)
		UUID exchangeId = seedEvent(context, SeedKeys.EVENT_EXCHANGE, new SeedEvent(
			guitarId, guitarName, "Giao lưu các CLB Âm nhạc liên trường",
			"Buổi giao lưu biểu diễn và chia sẻ kinh nghiệm tổ chức đêm nhạc giữa CLB Guitar Sinh viên và các CLB âm nhạc bạn.",
			clock.dayAt(10, 18, 0), clock.dayAt(10, 21, 0), "HYBRID", "Sân khấu ngoài trời khu B",
			"https://meet.example.com/gsv-exchange", 60, clock.dayAt(9, 18, 0), true, true, "REGISTRATION_OPEN",
			huy, anh, huy, false, null),
			"events/exchange.jpg", huy);
		assignEventRole(guitarId, huy, PositionRole.EVENT_LEAD, exchangeId, exchangeId, clock.day(-8), anh, null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(exchangeId, guitarId, ha, "RECONFIRM_PENDING",
			clock.dayAt(-6, 12), clock.dayAt(2, 20), null, null);
		eventProvisioning.addMemberRegistrationIfMissing(exchangeId, guitarId, bao, "CONFIRMED",
			clock.dayAt(-5, 10), null, null, null);
		context.findClub(SeedKeys.CLUB_ENGLISH).ifPresent(englishId -> eventProvisioning.addCoHostIfMissing(
			exchangeId, guitarId, englishId, "CLB Tiếng Anh Giao tiếp",
			"Mời CLB Tiếng Anh tham gia dẫn chương trình giao lưu quốc tế.", anh, clock.dayAt(-2, 11),
			"SENT", null, null, null));

		// 4. ONGOING (luôn đang diễn ra hôm nay để test điểm danh sự kiện & QR!)
		UUID livestreamId = seedEvent(context, SeedKeys.EVENT_LIVESTREAM, new SeedEvent(
			guitarId, guitarName, "Livestream Guitar Góc Sân Trường",
			"Phiên phát trực tiếp acoustic tương tác theo yêu cầu khán giả, kết hợp mini-game giới thiệu CLB.",
			clock.dayAt(-1, 18, 0), clock.dayAt(1, 22, 0), "ONLINE", "Phòng thu CLB & Fanpage GSV",
			"https://stream.example.com/gsv-live", 80, clock.dayAt(-1, 17, 0), true, true, "ONGOING",
			kiet, anh, kiet, false, null),
			"events/livestream.jpg", kiet);
		assignEventRole(guitarId, kiet, PositionRole.EVENT_LEAD, livestreamId, livestreamId, clock.day(-10), anh, null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(livestreamId, guitarId, ha, "CONFIRMED", clock.dayAt(-5, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(livestreamId, guitarId, linh, "CONFIRMED", clock.dayAt(-5, 10), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(livestreamId, guitarId, vy, "CONFIRMED", clock.dayAt(-4, 14), null, null, null);

		// 5. ENDED (vừa kết thúc 3 ngày trước -> có điểm danh sự kiện & quỹ đang mở chờ quyết toán)
		UUID buskingId = seedEvent(context, SeedKeys.EVENT_BUSKING, new SeedEvent(
			guitarId, guitarName, "Busking Phố đi bộ gây quỹ sách",
			"Buổi hát rong acoustic cuối tuần gây quỹ mua sách thiếu nhi cho thư viện vùng cao.",
			clock.dayAt(-3, 17, 0), clock.dayAt(-3, 20, 30), "OFFLINE", "Phố đi bộ trung tâm", null,
			40, clock.dayAt(-4, 18, 0), true, true, "ENDED", bao, anh, bao, false, null),
			"events/busking.jpg", bao);
		assignEventRole(guitarId, bao, PositionRole.EVENT_LEAD, buskingId, buskingId, clock.day(-18), anh, null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(buskingId, guitarId, ha, "CONFIRMED", clock.dayAt(-10, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(buskingId, guitarId, linh, "CONFIRMED", clock.dayAt(-10, 10), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(buskingId, guitarId, longId, "CONFIRMED", clock.dayAt(-9, 11), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(buskingId, guitarId, nam, "CONFIRMED", clock.dayAt(-9, 15), null, null, null);
		UUID buskingGuest = eventProvisioning.addGuestRegistrationIfMissing(buskingId, guitarId, "Lê Quang Vinh",
			"vinh.guest@demo.test", "0922333444", "GSV-BUSK-001", "CONFIRMED", clock.dayAt(-6, 13));
		context.putRegistration(GUEST_REG_BUSKING, buskingGuest);

		// 6. CLOSED (đã đóng & quyết toán quỹ -> lên báo cáo sự kiện & điểm đóng góp!)
		UUID welcomeId = seedEvent(context, SeedKeys.EVENT_WELCOME, new SeedEvent(
			guitarId, guitarName, "Đêm chào tân sinh viên – Giai điệu đầu tiên",
			"Đêm nhạc chào đón tân sinh viên K2026 với các tiết mục acoustic và góc trải nghiệm đàn miễn phí.",
			clock.dayAt(-25, 18, 0), clock.dayAt(-25, 21, 0), "OFFLINE", "Sân khấu chính Ký túc xá", null,
			150, clock.dayAt(-26, 20, 0), true, true, "CLOSED", anh, anh, huy, false, null),
			"events/welcome.jpg", anh);
		assignEventRole(guitarId, huy, PositionRole.EVENT_LEAD, welcomeId, welcomeId, clock.day(-40), anh,
			clock.day(-22), clock.dayAt(-22, 17), "Sự kiện đã đóng.");
		eventProvisioning.addMemberRegistrationIfMissing(welcomeId, guitarId, anh, "CONFIRMED", clock.dayAt(-32, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(welcomeId, guitarId, ha, "CONFIRMED", clock.dayAt(-31, 10), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(welcomeId, guitarId, bao, "CONFIRMED", clock.dayAt(-31, 11), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(welcomeId, guitarId, mai, "CONFIRMED", clock.dayAt(-30, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(welcomeId, guitarId, linh, "CONFIRMED", clock.dayAt(-30, 14), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(welcomeId, guitarId, longId, "CONFIRMED", clock.dayAt(-29, 15), null, null, null);
		UUID welcomeGuest = eventProvisioning.addGuestRegistrationIfMissing(welcomeId, guitarId, "Phạm Minh Châu",
			"chau.guest@demo.test", "0933444555", "GSV-WEL-001", "CONFIRMED", clock.dayAt(-28, 12));
		context.putRegistration(GUEST_REG_WELCOME, welcomeGuest);

		// 7. APPROVED (chưa mở đăng ký -> cho Trưởng BTC test nút Mở đăng ký)
		UUID contestId = seedEvent(context, SeedKeys.EVENT_CONTEST, new SeedEvent(
			guitarId, guitarName, "Cuộc thi Fingerstyle Sinh viên Mở rộng",
			"Sân chơi dành cho các bạn yêu thích thể loại guitar fingerstyle với 2 vòng thi Sơ loại và Chung kết.",
			clock.dayAt(28, 13, 30), clock.dayAt(28, 17, 30), "OFFLINE", "Hội trường B – Cơ sở 2", null,
			80, clock.dayAt(25, 20, 0), true, true, "APPROVED", nam, anh, nam, true, null),
			"events/contest.jpg", anh);
		assignEventRole(guitarId, nam, PositionRole.EVENT_LEAD, contestId, contestId, clock.day(-3), anh, null, null, null);

		// 8. PENDING_APPROVAL (cho Chủ nhiệm/Phó CN test duyệt đề xuất)
		seedEvent(context, SeedKeys.EVENT_RECORDING, new SeedEvent(
			guitarId, guitarName, "Dự án Thu âm Album Acoustic Mùa Xuân",
			"Thu âm 6 bản phối acoustic do thành viên CLB tự sáng tác và hòa âm, phát hành trên các nền tảng trực tuyến.",
			clock.dayAt(35, 9, 0), clock.dayAt(36, 17, 0), "OFFLINE", "Phòng thu Studio A", null,
			20, null, false, false, "PENDING_APPROVAL", ha, null, null, false, null),
			"events/recording.jpg", ha);

		// 9. DRAFT (cho thành viên chỉnh sửa & gửi duyệt)
		seedEvent(context, "e-spring-camp", new SeedEvent(
			guitarId, guitarName, "Trại sáng tác Acoustic Đầu Xuân",
			"Bản nháp chuyến dã ngoại kết hợp sáng tác nhạc và team-building đầu năm mới.",
			clock.dayAt(45, 7, 30), clock.dayAt(46, 18, 0), "OFFLINE", "Khu du lịch sinh thái Bửu Long", null,
			35, null, false, false, "DRAFT", vy, null, null, false, null),
			"events/fingerstyleCamp.jpg", vy);

		// 10. CANCELLED (lịch sử sự kiện đã hủy)
		UUID cancelledId = seedEvent(context, SeedKeys.EVENT_ACOUSTIC_SEP, new SeedEvent(
			guitarId, guitarName, "Đêm nhạc Acoustic Tháng 9",
			"Chương trình acoustic ngoài trời đầu năm học.",
			clock.dayAt(-45, 18, 30), clock.dayAt(-45, 21, 0), "OFFLINE", "Sân trung tâm", null,
			100, clock.dayAt(-46, 18, 0), true, true, "CANCELLED", linh, anh, linh, false,
			"Hủy do mưa bão kéo dài, đảm bảo an toàn cho thành viên và thiết bị âm thanh."),
			"events/acousticSep.jpg", linh);
		assignEventRole(guitarId, linh, PositionRole.EVENT_LEAD, cancelledId, cancelledId, clock.day(-60), anh,
			clock.day(-46), clock.dayAt(-45, 10), "Sự kiện đã hủy.");
	}

	private void seedEnglishEvents(SeedContext context) {
		UUID englishId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		if (englishId == null) {
			return;
		}
		UUID tu = context.account(SeedKeys.EMAIL_TU);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID tam = context.account(SeedKeys.EMAIL_TAM);

		UUID speakingId = seedEvent(context, SeedKeys.EVENT_SPEAKING, new SeedEvent(
			englishId, "CLB Tiếng Anh Giao tiếp", "Cuộc thi Hùng biện Tiếng Anh 2026",
			"Sân chơi tranh biện và thuyết trình bằng tiếng Anh chủ đề công nghệ và bền vững dành cho sinh viên toàn trường.",
			clock.dayAt(18, 8, 30), clock.dayAt(18, 12, 0), "OFFLINE", "Hội trường C – Cơ sở 1", null,
			100, clock.dayAt(16, 20, 0), true, true, "REGISTRATION_OPEN", ha, tu, ha, true, null),
			"events/speaking.jpg", tu);
		assignEventRole(englishId, ha, PositionRole.EVENT_LEAD, speakingId, speakingId, clock.day(-10), tu, null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(speakingId, englishId, tu, "CONFIRMED", clock.dayAt(-5, 9), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(speakingId, englishId, tam, "CONFIRMED", clock.dayAt(-4, 14), null, null, null);
	}

	private void seedVolunteerEvents(SeedContext context) {
		UUID volunteerId = context.findClub(SeedKeys.CLUB_VOLUNTEER).orElse(null);
		if (volunteerId == null) {
			return;
		}
		UUID tam = context.account(SeedKeys.EMAIL_TAM);
		UUID anh = context.account(SeedKeys.EMAIL_ANH);
		UUID hieu = context.account(SeedKeys.EMAIL_HIEU);

		UUID charityId = seedEvent(context, SeedKeys.EVENT_CHARITY, new SeedEvent(
			volunteerId, "Đội Tình nguyện Xanh", "Chiến dịch Chủ nhật Xanh & Đổi rác lấy cây",
			"Hoạt động thu gom phân loại rác thải nhựa, trồng cây xanh khuôn viên và tuyên truyền sống xanh.",
			clock.dayAt(12, 7, 0), clock.dayAt(12, 11, 30), "OFFLINE", "Công viên Công nghệ & Ký túc xá", null,
			80, clock.dayAt(11, 18, 0), true, true, "REGISTRATION_OPEN", tam, tam, tam, false, null),
			"events/charity.jpg", tam);
		assignEventRole(volunteerId, tam, PositionRole.EVENT_LEAD, charityId, charityId, clock.day(-7), tam, null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(charityId, volunteerId, anh, "CONFIRMED", clock.dayAt(-3, 8), null, null, null);
		eventProvisioning.addMemberRegistrationIfMissing(charityId, volunteerId, hieu, "CONFIRMED", clock.dayAt(-2, 9), null, null, null);
	}

	private UUID seedEvent(SeedContext context, String key, SeedEvent spec, String coverMediaPath, UUID uploaderId) {
		UUID eventId = eventProvisioning.createEventIfMissing(spec);
		context.putEvent(key, eventId);
		if (coverMediaPath != null && !eventProvisioning.hasCover(eventId)) {
			mediaLoader.uploadMedia(FileCategory.EVENT_COVER, uploaderId, coverMediaPath)
				.ifPresent(fileId -> eventProvisioning.attachCover(eventId, fileId));
		}
		return eventId;
	}

	private void assignEventRole(UUID clubId, UUID accountId, PositionRole role, UUID eventId, UUID scopeId,
		LocalDate startOn, UUID assignedBy, LocalDate finishedOn, Instant finishedAt, String finishReason) {
		orgProvisioning.assignEventPositionIfMissing(clubId, accountId, role, eventId, scopeId, startOn, assignedBy,
			finishedOn, finishedAt, finishReason);
	}

}
