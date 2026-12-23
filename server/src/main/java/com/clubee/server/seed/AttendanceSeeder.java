package com.clubee.server.seed;

import com.clubee.server.modules.attendance.api.AttendanceProvisioning;
import com.clubee.server.modules.attendance.api.AttendanceProvisioning.SeedSession;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class AttendanceSeeder {

	private static final Logger log = LoggerFactory.getLogger(AttendanceSeeder.class);

	private final AttendanceProvisioning attendanceProvisioning;

	private final SeedClock clock;

	public AttendanceSeeder(AttendanceProvisioning attendanceProvisioning, SeedClock clock) {
		this.attendanceProvisioning = attendanceProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarSessions(context);
		seedEnglishSessions(context);
		seedEventAttendance(context);
		log.info("Seed buổi sinh hoạt, đăng ký, xin vắng và điểm danh hoàn tất");
	}

	private void seedGuitarSessions(SeedContext context) {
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
		UUID tram = context.account(SeedKeys.EMAIL_TRAM);
		UUID kiet = context.account(SeedKeys.EMAIL_KIET);
		UUID yen = context.account(SeedKeys.EMAIL_YEN);
		UUID khoa = context.account(SeedKeys.EMAIL_KHOA);
		UUID thao = context.account(SeedKeys.EMAIL_THAO);
		UUID son = context.account(SeedKeys.EMAIL_SON);

		// 1. Buổi sinh hoạt quá khứ #1 (đã chốt điểm danh + 1 lịch sử sửa điểm danh)
		UUID past1 = attendanceProvisioning.createSessionIfMissing(new SeedSession(
			guitarId, "CLUB", null, "Sinh hoạt tuần 10 – Đệm hát Ballad cơ bản",
			"Ôn tập hợp âm chặn, kỹ thuật rải dây 6/8 và ghép nhóm đệm hát cho thành viên mới.",
			clock.dayAt(-14, 18, 0), clock.dayAt(-14, 20, 0), "Phòng sinh hoạt B204",
			null, null, anh, anh, clock.dayAt(-14, 20, 15)));
		context.putSession(SeedKeys.SESSION_WEEKLY_PAST_1, past1);

		Instant p1At = clock.dayAt(-14, 18, 10);
		recordSession(past1, guitarId, anh, "PRESENT", "MANUAL", p1At, anh);
		recordSession(past1, guitarId, bao, "PRESENT", "QR", p1At, bao);
		recordSession(past1, guitarId, ha, "PRESENT", "QR", p1At, ha);
		recordSession(past1, guitarId, huy, "PRESENT", "MANUAL", p1At, anh);
		recordSession(past1, guitarId, mai, "LATE", "QR", clock.dayAt(-14, 18, 25), mai);
		recordSession(past1, guitarId, linh, "PRESENT", "QR", p1At, linh);
		recordSession(past1, guitarId, longId, "PRESENT", "QR", p1At, longId);
		recordSession(past1, guitarId, vy, "PRESENT", "QR", p1At, vy);
		UUID namRec = recordSession(past1, guitarId, nam, "PRESENT", "MANUAL", clock.dayAt(-14, 21, 0), anh);
		attendanceProvisioning.addSessionAttendanceChangeIfMissing(namRec, anh, clock.dayAt(-14, 21, 0),
			"ABSENT", "PRESENT", "Bạn có mặt nhưng quên quét QR, đã xác nhận lại cùng Ban chuyên môn.");
		recordSession(past1, guitarId, tram, "LATE", "MANUAL", clock.dayAt(-14, 18, 30), anh);
		recordSession(past1, guitarId, kiet, "PRESENT", "QR", p1At, kiet);
		recordSession(past1, guitarId, khoa, "EXCUSED", "MANUAL", p1At, anh);
		recordSession(past1, guitarId, thao, "ABSENT", "MANUAL", clock.dayAt(-14, 20, 10), anh);
		recordSession(past1, guitarId, son, "PRESENT", "QR", p1At, son);

		// 2. Buổi sinh hoạt quá khứ #2 (đã chốt điểm danh)
		UUID past2 = attendanceProvisioning.createSessionIfMissing(new SeedSession(
			guitarId, "CLUB", null, "Sinh hoạt tuần 11 – Ghép ban nhạc Acoustic",
			"Phân nhóm tiết mục dự kiến cho Đêm nhạc Mùa Đông và khớp tempo cùng Cajon.",
			clock.dayAt(-7, 18, 0), clock.dayAt(-7, 20, 30), "Hội trường nhỏ C102",
			null, null, huy, huy, clock.dayAt(-7, 20, 40)));
		context.putSession(SeedKeys.SESSION_WEEKLY_PAST_2, past2);

		Instant p2At = clock.dayAt(-7, 18, 8);
		recordSession(past2, guitarId, anh, "PRESENT", "QR", p2At, anh);
		recordSession(past2, guitarId, bao, "PRESENT", "QR", p2At, bao);
		recordSession(past2, guitarId, ha, "LATE", "QR", clock.dayAt(-7, 18, 22), ha);
		recordSession(past2, guitarId, huy, "PRESENT", "MANUAL", p2At, huy);
		recordSession(past2, guitarId, mai, "PRESENT", "QR", p2At, mai);
		recordSession(past2, guitarId, linh, "PRESENT", "QR", p2At, linh);
		recordSession(past2, guitarId, longId, "PRESENT", "QR", p2At, longId);
		recordSession(past2, guitarId, vy, "EXCUSED", "MANUAL", p2At, huy);
		recordSession(past2, guitarId, nam, "PRESENT", "QR", p2At, nam);
		recordSession(past2, guitarId, kiet, "PRESENT", "QR", p2At, kiet);
		recordSession(past2, guitarId, khoa, "PRESENT", "QR", p2At, khoa);
		recordSession(past2, guitarId, thao, "PRESENT", "QR", p2At, thao);

		// 3. Buổi sinh hoạt HÔM NAY (luôn mở trong ngày để test điểm danh QR & điểm danh tay!)
		UUID todaySession = attendanceProvisioning.createSessionIfMissing(new SeedSession(
			guitarId, "CLUB", null, "Sinh hoạt tuần 12 – Tổng duyệt tiết mục Đêm nhạc",
			"Tổng duyệt lần 1 các tiết mục acoustic và kiểm tra danh sách thiết bị âm thanh.",
			clock.dayAt(0, 0, 5), clock.dayAt(0, 23, 55), "Phòng sinh hoạt B204",
			null, null, anh, null, null));
		context.putSession(SeedKeys.SESSION_TODAY, todaySession);
		recordSession(todaySession, guitarId, anh, "PRESENT", "MANUAL", clock.dayAt(0, 8, 5), anh);
		recordSession(todaySession, guitarId, bao, "PRESENT", "QR", clock.dayAt(0, 8, 10), bao);

		// 4. Buổi sắp tới có giới hạn chỗ (capacity=2 -> test đăng ký/waitlist)
		UUID upcomingCap = attendanceProvisioning.createSessionIfMissing(new SeedSession(
			guitarId, "CLUB", null, "Workshop luyện nhịp & hòa âm nâng cao",
			"Buổi hướng dẫn nhóm nhỏ về cảm âm, phối bè và xử lý bài hát acoustic.",
			clock.dayAt(4, 18, 0), clock.dayAt(4, 20, 0), "Phòng tập nhạc B105",
			2, clock.dayAt(3, 20, 0), huy, null, null));
		context.putSession(SeedKeys.SESSION_UPCOMING_CAP, upcomingCap);
		attendanceProvisioning.addSessionRegistrationIfMissing(upcomingCap, guitarId, kiet, "CONFIRMED",
			clock.dayAt(-2, 10), null);
		attendanceProvisioning.addSessionRegistrationIfMissing(upcomingCap, guitarId, khoa, "CONFIRMED",
			clock.dayAt(-2, 11), null);
		attendanceProvisioning.addSessionRegistrationIfMissing(upcomingCap, guitarId, tram, "WAITLISTED",
			clock.dayAt(-1, 14), null);
		attendanceProvisioning.addSessionRegistrationIfMissing(upcomingCap, guitarId, thao, "CANCELLED",
			clock.dayAt(-2, 9), clock.dayAt(-1, 16));

		// 5. Buổi sắp tới không giới hạn chỗ (test xin phép vắng đủ trạng thái)
		UUID rehearsal = attendanceProvisioning.createSessionIfMissing(new SeedSession(
			guitarId, "CLUB", null, "Tập dượt sân khấu Đêm nhạc Mùa Đông",
			"Chạy thử kịch bản MC, thứ tự ra vào sân khấu và kiểm âm toàn bộ dàn nhạc cụ.",
			clock.dayAt(6, 17, 30), clock.dayAt(6, 20, 30), "Hội trường A – Cơ sở 1",
			null, null, bao, null, null));
		context.putSession(SeedKeys.SESSION_UPCOMING_REHEARSAL, rehearsal);
		attendanceProvisioning.addAbsenceRequestIfMissing(rehearsal, guitarId, khoa,
			"Trùng lịch thi giữa kỳ môn Hệ điều hành vào tối thứ Năm.", "PENDING", null, null, null);
		attendanceProvisioning.addAbsenceRequestIfMissing(rehearsal, guitarId, yen,
			"Đang trong kỳ trao đổi sinh viên nên không thể có mặt trực tiếp.", "APPROVED",
			anh, clock.dayAt(-1, 10), "Chấp nhận, chúc bạn học tốt.");
		attendanceProvisioning.addAbsenceRequestIfMissing(rehearsal, guitarId, tram,
			"Bận việc cá nhân đột xuất.", "REJECTED",
			anh, clock.dayAt(-1, 11), "Buổi tổng duyệt bắt buộc, vui lòng sắp xếp hỗ trợ ít nhất 1 tiếng đầu.");
		attendanceProvisioning.addAbsenceRequestIfMissing(rehearsal, guitarId, nam,
			"Ban đầu tưởng trùng lịch học bù nhưng đã dời sang cuối tuần.", "WITHDRAWN", null, null, null);

		// 6. Buổi sinh hoạt theo Ban Truyền thông (để Báo cáo theo Ban có số liệu điểm danh!)
		context.findDepartment(SeedKeys.DEPT_MEDIA).ifPresent(mediaDeptId -> {
			UUID mediaSession = attendanceProvisioning.createSessionIfMissing(new SeedSession(
				guitarId, "DEPARTMENT", mediaDeptId, "Họp Ban Truyền thông – Kế hoạch truyền thông Mùa Đông",
				"Chốt lịch đăng bài, phân công thiết kế poster, quay teaser và chụp ảnh hậu trường.",
				clock.dayAt(-5, 19, 0), clock.dayAt(-5, 20, 30), "Phòng họp nhóm Thư viện",
				null, null, linh, linh, clock.dayAt(-5, 20, 45)));
			context.putSession(SeedKeys.SESSION_MEDIA_DEPT, mediaSession);
			Instant mAt = clock.dayAt(-5, 19, 5);
			recordSession(mediaSession, guitarId, linh, "PRESENT", "MANUAL", mAt, linh);
			recordSession(mediaSession, guitarId, ha, "PRESENT", "QR", mAt, ha);
			recordSession(mediaSession, guitarId, vy, "PRESENT", "QR", mAt, vy);
		});
	}

	private void seedEnglishSessions(SeedContext context) {
		UUID englishId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		if (englishId == null) {
			return;
		}
		UUID tu = context.account(SeedKeys.EMAIL_TU);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID bao = context.account(SeedKeys.EMAIL_BAO);
		UUID tam = context.account(SeedKeys.EMAIL_TAM);

		UUID enSession = attendanceProvisioning.createSessionIfMissing(new SeedSession(
			englishId, "CLUB", null, "English Speaking Meetup – Technology & Future",
			"Thảo luận nhóm nhỏ bằng tiếng Anh về AI trong giáo dục và kỹ năng thuyết trình tự tin.",
			clock.dayAt(-6, 18, 30), clock.dayAt(-6, 20, 30), "Phòng A301",
			null, null, tu, tu, clock.dayAt(-6, 20, 40)));
		context.putSession(SeedKeys.SESSION_EN_WEEKLY, enSession);
		Instant at = clock.dayAt(-6, 18, 35);
		recordSession(enSession, englishId, tu, "PRESENT", "MANUAL", at, tu);
		recordSession(enSession, englishId, ha, "PRESENT", "QR", at, ha);
		recordSession(enSession, englishId, bao, "LATE", "QR", clock.dayAt(-6, 18, 50), bao);
		recordSession(enSession, englishId, tam, "PRESENT", "QR", at, tam);
	}

	private void seedEventAttendance(SeedContext context) {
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
		UUID nam = context.account(SeedKeys.EMAIL_NAM);

		// Event CLOSED: Đêm chào tân sinh viên (-25 ngày)
		context.findEvent(SeedKeys.EVENT_WELCOME).ifPresent(welcomeId -> {
			LocalDate day = clock.day(-25);
			Instant at = clock.dayAt(-25, 18, 15);
			attendanceProvisioning.ensureEventAttendanceDay(welcomeId, guitarId, day, huy, clock.dayAt(-25, 21, 15));
			attendanceProvisioning.addEventAttendanceRecordIfMissing(welcomeId, guitarId, day, anh, "PRESENT", "QR", false, huy, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(welcomeId, guitarId, day, ha, "PRESENT", "QR", false, huy, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(welcomeId, guitarId, day, bao, "PRESENT", "QR", false, huy, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(welcomeId, guitarId, day, mai, "LATE", "MANUAL", false, huy, clock.dayAt(-25, 18, 30));
			attendanceProvisioning.addEventAttendanceRecordIfMissing(welcomeId, guitarId, day, linh, "PRESENT", "QR", false, huy, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(welcomeId, guitarId, day, longId, "PRESENT", "QR", false, huy, at);
			context.findRegistration(EventSeeder.GUEST_REG_WELCOME).ifPresent(regId ->
				attendanceProvisioning.addEventGuestCheckInIfMissing(welcomeId, guitarId, day, regId, huy, at));
		});

		// Event ENDED: Busking Phố đi bộ (-3 ngày)
		context.findEvent(SeedKeys.EVENT_BUSKING).ifPresent(buskingId -> {
			LocalDate day = clock.day(-3);
			Instant at = clock.dayAt(-3, 17, 15);
			attendanceProvisioning.ensureEventAttendanceDay(buskingId, guitarId, day, bao, clock.dayAt(-3, 20, 45));
			attendanceProvisioning.addEventAttendanceRecordIfMissing(buskingId, guitarId, day, ha, "PRESENT", "QR", false, bao, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(buskingId, guitarId, day, linh, "PRESENT", "QR", false, bao, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(buskingId, guitarId, day, longId, "PRESENT", "MANUAL", false, bao, at);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(buskingId, guitarId, day, nam, "ABSENT", "MANUAL", false, bao, clock.dayAt(-3, 20, 30));
			context.findRegistration(EventSeeder.GUEST_REG_BUSKING).ifPresent(regId ->
				attendanceProvisioning.addEventGuestCheckInIfMissing(buskingId, guitarId, day, regId, bao, at));
		});

		// Event ONGOING: Livestream hôm nay (mở điểm danh chưa chốt)
		context.findEvent(SeedKeys.EVENT_LIVESTREAM).ifPresent(liveId -> {
			LocalDate today = clock.today();
			attendanceProvisioning.ensureEventAttendanceDay(liveId, guitarId, today, null, null);
			attendanceProvisioning.addEventAttendanceRecordIfMissing(liveId, guitarId, today, linh, "PRESENT", "QR",
				false, linh, clock.dayAt(0, 9, 0));
		});
	}

	private UUID recordSession(UUID sessionId, UUID clubId, UUID accountId, String status, String method,
		Instant recordedAt, UUID recordedBy) {
		return attendanceProvisioning.addSessionAttendanceIfMissing(sessionId, clubId, accountId, status, method,
			recordedAt, recordedBy, false);
	}

}
