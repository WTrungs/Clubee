package com.clubee.server.seed;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditProvisioning;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class AuditSeeder {

	private static final Logger log = LoggerFactory.getLogger(AuditSeeder.class);

	private final AuditProvisioning auditProvisioning;

	private final SeedClock clock;

	public AuditSeeder(AuditProvisioning auditProvisioning, SeedClock clock) {
		this.auditProvisioning = auditProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		UUID guitarId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		if (guitarId == null) {
			return;
		}
		UUID anh = context.account(SeedKeys.EMAIL_ANH);
		UUID mai = context.account(SeedKeys.EMAIL_MAI);
		UUID huy = context.account(SeedKeys.EMAIL_HUY);
		UUID linh = context.account(SeedKeys.EMAIL_LINH);

		auditProvisioning.recordIfMissing(clock.dayAt(-64, 9), anh, "Nguyễn Minh Anh", guitarId,
			"UPDATE_CLUB_SETTINGS", AuditObjectType.CLUB, guitarId.toString(), "CLB Guitar Sinh viên",
			Map.of("contributionLeaderboardEnabled", false),
			Map.of("contributionLeaderboardEnabled", true),
			"Bật bảng xếp hạng điểm đóng góp cho nhiệm kỳ 2026–2027.");

		context.findCustomRole(SeedKeys.ROLE_SECRETARY).ifPresent(roleId ->
			auditProvisioning.recordIfMissing(clock.dayAt(-62, 10), anh, "Nguyễn Minh Anh", guitarId,
				"CREATE_ROLE", AuditObjectType.ROLE, roleId.toString(), "Thư ký",
				null, Map.of("name", "Thư ký", "level", 4, "scope", "CLUB"),
				"Tạo role Thư ký hỗ trợ quản lý tài liệu và thông báo CLB."));

		auditProvisioning.recordIfMissing(clock.dayAt(-60, 8), anh, "Nguyễn Minh Anh", guitarId,
			"UPDATE_CONTRIBUTION_RULES", AuditObjectType.CONTRIBUTION, guitarId.toString(), "Bộ quy tắc điểm #2",
			Map.of("attendancePresent", 4, "taskDone", 8),
			Map.of("attendancePresent", 5, "taskDone", 10),
			"Điều chỉnh tăng điểm chuyên cần và hoàn thành công việc từ đầu nhiệm kỳ.");

		auditProvisioning.recordIfMissing(clock.dayAt(-30, 16), mai, "Võ Ngọc Mai", guitarId,
			"POST_TRANSACTION", AuditObjectType.TRANSACTION, guitarId.toString(),
			"Mua 10 bộ dây đàn Elixir & 5 capo dự phòng cho kho CLB",
			Map.of("status", "APPROVED"), Map.of("status", "POSTED", "amount", 850000),
			"Ghi sổ khoản chi đã có đủ hóa đơn.");

		context.findSession(SeedKeys.SESSION_WEEKLY_PAST_1).ifPresent(s1 ->
			auditProvisioning.recordIfMissing(clock.dayAt(-14, 21), anh, "Nguyễn Minh Anh", guitarId,
				"EDIT_ATTENDANCE", AuditObjectType.ATTENDANCE, s1.toString(),
				"Sinh hoạt tuần 10 – Đệm hát Ballad cơ bản",
				Map.of("status", "ABSENT"), Map.of("status", "PRESENT"),
				"Bạn Đỗ Nhật Nam có mặt nhưng quên quét QR."));

		context.findEvent(SeedKeys.EVENT_WELCOME).ifPresent(welcomeId ->
			auditProvisioning.recordIfMissing(clock.dayAt(-22, 16), mai, "Võ Ngọc Mai", guitarId,
				"SETTLE_EVENT_FUND", AuditObjectType.TRANSACTION, welcomeId.toString(),
				"Đêm chào tân sinh viên – Giai điệu đầu tiên",
				Map.of("fundStatus", "OPEN"), Map.of("fundStatus", "SETTLED", "returnedToGeneral", 600000),
				"Hoàn tất quyết toán quỹ sự kiện và kết chuyển số dư về quỹ chung."));

		auditProvisioning.recordIfMissing(clock.dayAt(-4, 15), anh, "Nguyễn Minh Anh", guitarId,
			"ADJUST_CONTRIBUTION", AuditObjectType.CONTRIBUTION, context.account(SeedKeys.EMAIL_HA).toString(),
			"Lê Thu Hà (+5 điểm)", null, Map.of("points", 5),
			"Hỗ trợ quay và dựng video giới thiệu CLB rất nhiệt tình.");

		auditProvisioning.recordIfMissing(clock.dayAt(-2, 14), huy, "Phạm Gia Huy", guitarId,
			"APPROVE_EVENT", AuditObjectType.CLUB,
			context.findEvent(SeedKeys.EVENT_CONTEST).map(UUID::toString).orElse(guitarId.toString()),
			"Cuộc thi Fingerstyle Sinh viên Mở rộng",
			Map.of("status", "PENDING_APPROVAL"), Map.of("status", "APPROVED"),
			"Thống nhất kế hoạch tổ chức và phân công Trưởng BTC.");

		auditProvisioning.recordIfMissing(clock.dayAt(-1, 10), linh, "Đặng Khánh Linh", guitarId,
			"PUBLISH_NEWS", AuditObjectType.CLUB, guitarId.toString(),
			"Đêm nhạc Mùa Đông 2026 chính thức mở đăng ký giữ chỗ",
			Map.of("status", "DRAFT"), Map.of("status", "PUBLISHED"), null);

		log.info("Seed nhật ký thao tác hoàn tất");
	}

}
