package com.clubee.server.seed;

import com.clubee.server.modules.finance.api.FinanceProvisioning;
import com.clubee.server.modules.finance.api.FinanceProvisioning.SeedAdvance;
import com.clubee.server.modules.finance.api.FinanceProvisioning.SeedAdvanceLine;
import com.clubee.server.modules.finance.api.FinanceProvisioning.SeedDuesItem;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class FinanceSeeder {

	private static final Logger log = LoggerFactory.getLogger(FinanceSeeder.class);

	private final FinanceProvisioning financeProvisioning;

	private final MembershipQuery membershipQuery;

	private final SeedClock clock;

	public FinanceSeeder(FinanceProvisioning financeProvisioning, MembershipQuery membershipQuery, SeedClock clock) {
		this.financeProvisioning = financeProvisioning;
		this.membershipQuery = membershipQuery;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarFinance(context);
		seedOtherClubFinance(context);
		log.info("Seed quỹ, giao dịch thu chi, đợt đóng quỹ và tạm ứng hoàn tất");
	}

	private void seedGuitarFinance(SeedContext context) {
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
		UUID son = context.account(SeedKeys.EMAIL_SON);

		// 1. Quỹ chung + Quỹ sự kiện (OPEN & SETTLED)
		UUID generalFund = financeProvisioning.ensureGeneralFund(guitarId);
		context.putFund("fund-guitar-general", generalFund);

		UUID winterFund = context.findEvent(SeedKeys.EVENT_WINTER)
			.map(eventId -> financeProvisioning.ensureEventFund(guitarId, eventId, null, null))
			.orElse(null);
		UUID buskingFund = context.findEvent(SeedKeys.EVENT_BUSKING)
			.map(eventId -> financeProvisioning.ensureEventFund(guitarId, eventId, null, null))
			.orElse(null);
		UUID welcomeFund = context.findEvent(SeedKeys.EVENT_WELCOME)
			.map(eventId -> financeProvisioning.ensureEventFund(guitarId, eventId, mai, clock.dayAt(-22, 16)))
			.orElse(null);

		// 2. Giao dịch quỹ chung (rải trong 45 ngày gần nhất để báo cáo 60 ngày có đủ số liệu!)
		financeProvisioning.addIncomeIfMissing(generalFund, 6_500_000L, "SPONSORSHIP",
			"Tài trợ tiền mặt học kỳ I từ Cửa hàng Nhạc cụ Hòa Âm", clock.day(-40), mai, clock.dayAt(-40, 10));
		financeProvisioning.addIncomeIfMissing(generalFund, 2_400_000L, "OTHER_INCOME",
			"Kết chuyển số dư quỹ nhiệm kỳ 2025–2026 bàn giao sang", clock.day(-38), mai, clock.dayAt(-38, 9));
		financeProvisioning.addIncomeIfMissing(generalFund, 1_850_000L, "EVENT_REVENUE",
			"Đóng góp tự nguyện từ khán giả Đêm chào tân sinh viên", clock.day(-24), mai, clock.dayAt(-24, 15));

		financeProvisioning.addExpenseIfMissing(generalFund, 850_000L, 850_000L, "EQUIPMENT",
			"Mua 10 bộ dây đàn Elixir & 5 capo dự phòng cho kho CLB", "POSTED",
			longId, anh, mai, clock.day(-30), clock.dayAt(-30, 16), "Đủ hóa đơn cửa hàng nhạc cụ.", false);

		// Khoản chi vượt có tạo khoản bổ sung tự động (supplement)
		financeProvisioning.addExpenseIfMissing(generalFund, 600_000L, 720_000L, "PRINTING",
			"In ấn băng rôn & standee quảng bá tuyển thành viên đầu kỳ", "POSTED",
			linh, anh, mai, clock.day(-18), clock.dayAt(-18, 14),
			"Phát sinh thêm 120.000đ tiền cán màng chống nước.", true);

		financeProvisioning.addExpenseIfMissing(generalFund, 450_000L, null, "FOOD",
			"Mua nước suối và bánh nhẹ cho buổi tổng duyệt tuần 12", "APPROVED",
			khoa, anh, null, clock.day(-2), clock.dayAt(-2, 11), null, false);

		financeProvisioning.addExpenseIfMissing(generalFund, 1_200_000L, null, "EQUIPMENT",
			"Đề xuất mua 2 dây cáp âm thanh chống nhiễu và túi đựng loa", "PROPOSED",
			longId, null, null, clock.day(-1), clock.dayAt(-1, 15), null, false);

		financeProvisioning.addExpenseIfMissing(generalFund, 1_500_000L, null, "OTHER_EXPENSE",
			"Mua đèn trang trí sân khấu loại cao cấp", "REJECTED",
			vy, anh, null, clock.day(-12), clock.dayAt(-12, 17),
			"Vượt định mức chi quý này, đề nghị thuê thay vì mua mới.", false);

		// 3. Giao dịch Quỹ sự kiện Đêm nhạc Mùa Đông (OPEN)
		if (winterFund != null) {
			financeProvisioning.addTransferIfMissing(generalFund, winterFund, 3_000_000L,
				"Cấp kinh phí ban đầu từ Quỹ chung cho Đêm nhạc Mùa Đông 2026", clock.day(-10), mai,
				clock.dayAt(-10, 10));
			financeProvisioning.addIncomeIfMissing(winterFund, 2_500_000L, "SPONSORSHIP",
				"Tài trợ đồng hành Đêm nhạc Mùa Đông – Trung tâm Anh ngữ Horizon", clock.day(-6), mai,
				clock.dayAt(-6, 14));
			financeProvisioning.addExpenseIfMissing(winterFund, 1_600_000L, 1_600_000L, "VENUE",
				"Đặt cọc 50% thuê dàn âm thanh – ánh sáng Hội trường A", "POSTED",
				bao, anh, mai, clock.day(-4), clock.dayAt(-4, 16), "Chuyển khoản cọc kèm hợp đồng thuê.", false);
			financeProvisioning.addExpenseIfMissing(winterFund, 900_000L, null, "PRINTING",
				"Đề xuất in backdrop 4x2.5m và 150 vé mời Đêm nhạc Mùa Đông", "PROPOSED",
				linh, null, null, clock.day(-1), clock.dayAt(-1, 17), null, false);
		}

		// 4. Giao dịch Quỹ sự kiện Busking (ENDED, quỹ OPEN chờ quyết toán)
		if (buskingFund != null) {
			financeProvisioning.addIncomeIfMissing(buskingFund, 1_450_000L, "EVENT_REVENUE",
				"Quyên góp trực tiếp thùng quỹ sách tại buổi Busking Phố đi bộ", clock.day(-3), mai,
				clock.dayAt(-3, 21));
			financeProvisioning.addExpenseIfMissing(buskingFund, 250_000L, 250_000L, "TRAVEL",
				"Thuê xe vận chuyển loa và nhạc cụ ra Phố đi bộ", "POSTED",
				longId, bao, mai, clock.day(-3), clock.dayAt(-3, 21, 30), "Đã thanh toán tài xế.", false);
		}

		// 5. Giao dịch Quỹ sự kiện Đêm chào tân sinh viên (SETTLED)
		if (welcomeFund != null) {
			financeProvisioning.addIncomeIfMissing(welcomeFund, 2_000_000L, "SPONSORSHIP",
				"Hỗ trợ kinh phí chào tân sinh viên từ Đoàn trường", clock.day(-28), mai, clock.dayAt(-28, 10));
			financeProvisioning.addExpenseIfMissing(welcomeFund, 1_400_000L, 1_400_000L, "VENUE",
				"Chi phí sân khấu, nước uống và hoa tặng khách mời Đêm chào tân", "POSTED",
				huy, anh, mai, clock.day(-25), clock.dayAt(-25, 22), "Đầy đủ chứng từ quyết toán.", false);
			financeProvisioning.addTransferIfMissing(welcomeFund, generalFund, 600_000L,
				"Quyết toán hoàn số dư Đêm chào tân sinh viên về Quỹ chung", clock.day(-22), mai,
				clock.dayAt(-22, 16));
		}

		// 6. Đợt đóng quỹ (1 OPEN + 1 CLOSED)
		UUID openCampaign = financeProvisioning.createDuesCampaignIfMissing(guitarId,
			"Quỹ sinh hoạt Học kỳ I năm học 2026–2027", 100_000L, clock.day(15), mai, clock.dayAt(-20, 9), null, null);
		seedDues(openCampaign, guitarId, anh, "Nguyễn Minh Anh", "Chuyên môn", null, null, null, null, null, 100_000L, -18, mai, generalFund);
		seedDues(openCampaign, guitarId, bao, "Trần Quốc Bảo", "Chuyên môn", null, null, null, null, null, 100_000L, -17, mai, generalFund);
		seedDues(openCampaign, guitarId, ha, "Lê Thu Hà", "Truyền thông", null, null, null, null, null, 50_000L, -10, mai, generalFund);
		seedDues(openCampaign, guitarId, huy, "Phạm Gia Huy", "Chuyên môn", null, null, null, null, null, 100_000L, -16, mai, generalFund);
		seedDues(openCampaign, guitarId, mai, "Võ Ngọc Mai", "Hậu cần", null, null, null, null, null, 100_000L, -19, mai, generalFund);
		seedDues(openCampaign, guitarId, linh, "Đặng Khánh Linh", "Truyền thông", null, null, null, null, null, 100_000L, -14, mai, generalFund);
		seedDues(openCampaign, guitarId, longId, "Bùi Đức Long", "Hậu cần", null, null, null, null, null, 0L, null, mai, generalFund);
		seedDues(openCampaign, guitarId, vy, "Hoàng Thảo Vy", "Truyền thông", "REDUCED", 50_000L,
			"Thành viên hoàn cảnh khó khăn, giảm 50% theo duyệt BCN.", anh, -15, 50_000L, -12, mai, generalFund);
		seedDues(openCampaign, guitarId, nam, "Đỗ Nhật Nam", "Chuyên môn", null, null, null, null, null, 0L, null, mai, generalFund);
		seedDues(openCampaign, guitarId, tram, "Ngô Bảo Trâm", "Hậu cần", null, null, null, null, null, 0L, null, mai, generalFund);
		seedDues(openCampaign, guitarId, yen, "Trịnh Hải Yến", "Truyền thông", "EXEMPT", null,
			"Đang tạm nghỉ đi trao đổi sinh viên một học kỳ.", anh, -15, 0L, null, mai, generalFund);
		seedDues(openCampaign, guitarId, kiet, "Lý Tuấn Kiệt", "Chuyên môn", null, null, null, null, null, 100_000L, -11, mai, generalFund);
		seedDues(openCampaign, guitarId, khoa, "Phan Anh Khoa", "Hậu cần", null, null, null, null, null, 50_000L, -8, mai, generalFund);
		seedDues(openCampaign, guitarId, son, "Tạ Hồng Sơn", "Đối ngoại", null, null, null, null, null, 100_000L, -9, mai, generalFund);

		UUID closedCampaign = financeProvisioning.createDuesCampaignIfMissing(guitarId,
			"Quỹ sinh hoạt Học kỳ II năm học 2025–2026", 80_000L, clock.day(-70), mai, clock.dayAt(-110, 9),
			mai, clock.dayAt(-65, 17));
		seedDues(closedCampaign, guitarId, anh, "Nguyễn Minh Anh", "Chuyên môn", null, null, null, null, null, 80_000L, -95, mai, generalFund);
		seedDues(closedCampaign, guitarId, ha, "Lê Thu Hà", "Truyền thông", null, null, null, null, null, 80_000L, -90, mai, generalFund);
		seedDues(closedCampaign, guitarId, bao, "Trần Quốc Bảo", "Chuyên môn", null, null, null, null, null, 80_000L, -88, mai, generalFund);

		// 7. Tạm ứng (đủ 6 trạng thái: PROPOSED, APPROVED, DISBURSED, PARTIALLY_SETTLED, SETTLED(REFUND), REJECTED)
		UUID advFund = winterFund != null ? winterFund : generalFund;
		financeProvisioning.addAdvanceIfMissing(new SeedAdvance(
			advFund, khoa, 500_000L, "Tạm ứng mua nước uống và vật tư hậu đài Đêm nhạc Mùa Đông", "FOOD",
			clock.day(18), "PROPOSED", null, null, null, null, null, List.of(), null, null, null));

		financeProvisioning.addAdvanceIfMissing(new SeedAdvance(
			advFund, linh, 800_000L, "Tạm ứng chi phí in tờ rơi và chạy quảng bá bài viết Đêm nhạc", "PRINTING",
			clock.day(16), "APPROVED", anh, clock.dayAt(-2, 14), null, null, null, List.of(), null, null, null));

		financeProvisioning.addAdvanceIfMissing(new SeedAdvance(
			generalFund, kiet, 400_000L, "Tạm ứng mua pin sạc và dây nối cho buổi Livestream", "EQUIPMENT",
			clock.day(-2), "DISBURSED", anh, clock.dayAt(-9, 10), null, mai, clock.day(-9),
			List.of(), null, null, null));

		financeProvisioning.addAdvanceIfMissing(new SeedAdvance(
			advFund, longId, 1_000_000L, "Tạm ứng mua vật tư trang trí sân khấu và vận chuyển đàn", "EQUIPMENT",
			clock.day(12), "PARTIALLY_SETTLED", anh, clock.dayAt(-7, 10), null, mai, clock.day(-7),
			List.of(
				new SeedAdvanceLine(450_000L, "Mua dây đèn fairy light và kẹp cố định", clock.day(-5), "CONFIRMED",
					clock.dayAt(-5, 16), mai, clock.dayAt(-4, 9), null),
				new SeedAdvanceLine(280_000L, "Thuê xe ba gác chở đàn từ kho sang Hội trường", clock.day(-2), "SUBMITTED",
					clock.dayAt(-2, 18), null, null, null),
				new SeedAdvanceLine(150_000L, "Mua băng keo và pin dự phòng (hóa đơn mờ)", clock.day(-4), "RETURNED",
					clock.dayAt(-4, 15), mai, clock.dayAt(-3, 10), "Ảnh hóa đơn bị mờ phần tổng tiền, vui lòng chụp lại rõ hơn.")),
			null, null, null));

		financeProvisioning.addAdvanceIfMissing(new SeedAdvance(
			generalFund, vy, 600_000L, "Tạm ứng in thẻ tên và quà mini-game Workshop Đệm hát", "PRINTING",
			clock.day(-10), "SETTLED", anh, clock.dayAt(-24, 9), null, mai, clock.day(-24),
			List.of(
				new SeedAdvanceLine(520_000L, "In 50 thẻ tên và mua 10 pick gảy làm quà tặng", clock.day(-21), "CONFIRMED",
					clock.dayAt(-21, 14), mai, clock.dayAt(-20, 10), null)),
			"REFUND", mai, clock.dayAt(-19, 15)));

		financeProvisioning.addAdvanceIfMissing(new SeedAdvance(
			generalFund, tram, 1_500_000L, "Tạm ứng đặt áo khoác đồng phục mùa đông", "OTHER_EXPENSE",
			clock.day(20), "REJECTED", anh, clock.dayAt(-5, 16),
			"Chưa có kế hoạch đặt áo khoác trong học kỳ này.", null, null, List.of(), null, null, null));
	}

	private void seedOtherClubFinance(SeedContext context) {
		context.findClub(SeedKeys.CLUB_ENGLISH).ifPresent(englishId -> {
			UUID tu = context.account(SeedKeys.EMAIL_TU);
			UUID ha = context.account(SeedKeys.EMAIL_HA);
			UUID general = financeProvisioning.ensureGeneralFund(englishId);
			financeProvisioning.addIncomeIfMissing(general, 3_500_000L, "SPONSORSHIP",
				"Tài trợ học thuật cho Cuộc thi Hùng biện Tiếng Anh 2026", clock.day(-15), tu, clock.dayAt(-15, 10));
			financeProvisioning.addExpenseIfMissing(general, 420_000L, 420_000L, "PRINTING",
				"In đề thi và giấy chứng nhận vòng sơ loại", "POSTED",
				ha, tu, tu, clock.day(-7), clock.dayAt(-7, 15), "Đủ biên nhận nhà in.", false);
		});
		context.findClub(SeedKeys.CLUB_VOLUNTEER).ifPresent(volId -> {
			UUID tam = context.account(SeedKeys.EMAIL_TAM);
			UUID general = financeProvisioning.ensureGeneralFund(volId);
			financeProvisioning.addIncomeIfMissing(general, 2_800_000L, "OTHER_INCOME",
				"Quỹ gây vốn bán cây xanh và sách cũ đầu học kỳ", clock.day(-20), tam, clock.dayAt(-20, 11));
		});
	}

	private void seedDues(UUID campaignId, UUID clubId, UUID accountId, String memberName, String deptName,
		String exemptionKind, Long reducedAmount, String exemptionReason, UUID exemptionBy, Integer exemptionDaysOffset,
		long paidAmount, Integer paidDaysOffset, UUID treasurerId, UUID generalFundId) {
		Optional<MembershipView> membership = membershipQuery.findCurrent(clubId, accountId);
		if (membership.isEmpty()) {
			return;
		}
		financeProvisioning.addDuesItemIfMissing(new SeedDuesItem(
			campaignId,
			clubId,
			membership.get().id(),
			accountId,
			memberName,
			deptName,
			exemptionKind,
			reducedAmount,
			exemptionReason,
			exemptionBy,
			exemptionDaysOffset == null ? null : clock.dayAt(exemptionDaysOffset, 10),
			paidAmount,
			paidDaysOffset == null ? null : clock.day(paidDaysOffset),
			paidDaysOffset == null ? null : treasurerId,
			paidDaysOffset == null ? null : clock.dayAt(paidDaysOffset, 15),
			generalFundId));
	}

}
