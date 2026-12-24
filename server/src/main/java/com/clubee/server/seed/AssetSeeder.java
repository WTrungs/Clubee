package com.clubee.server.seed;

import com.clubee.server.modules.asset.api.AssetProvisioning;
import com.clubee.server.modules.asset.api.AssetProvisioning.SeedAsset;
import com.clubee.server.modules.asset.api.AssetProvisioning.SeedIncident;
import com.clubee.server.modules.asset.api.AssetProvisioning.SeedLoan;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class AssetSeeder {

	private static final Logger log = LoggerFactory.getLogger(AssetSeeder.class);

	private final AssetProvisioning assetProvisioning;

	private final SeedClock clock;

	public AssetSeeder(AssetProvisioning assetProvisioning, SeedClock clock) {
		this.assetProvisioning = assetProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		seedGuitarAssets(context);
		seedOtherClubAssets(context);
		log.info("Seed tài sản, lịch sử, phiếu mượn và sự cố tài sản hoàn tất");
	}

	private void seedGuitarAssets(SeedContext context) {
		UUID guitarId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		if (guitarId == null) {
			return;
		}
		UUID anh = context.account(SeedKeys.EMAIL_ANH);
		UUID bao = context.account(SeedKeys.EMAIL_BAO);
		UUID ha = context.account(SeedKeys.EMAIL_HA);
		UUID longId = context.account(SeedKeys.EMAIL_LONG);
		UUID kiet = context.account(SeedKeys.EMAIL_KIET);
		UUID khoa = context.account(SeedKeys.EMAIL_KHOA);
		UUID linh = context.account(SeedKeys.EMAIL_LINH);
		UUID nam = context.account(SeedKeys.EMAIL_NAM);

		UUID guitarAsset = assetProvisioning.createAssetIfMissing(new SeedAsset(
			guitarId, "Đàn Guitar Acoustic Yamaha F310", "INSTRUMENT", 3_400_000L, "Phòng kho B105 – Tủ 1",
			longId, "Đàn dùng chung cho buổi sinh hoạt và workshop tân sinh viên.",
			5, 1, 0, 0, anh, "Nguyễn Minh Anh", clock.dayAt(-120, 9)));
		context.putAsset(SeedKeys.ASSET_GUITAR, guitarAsset);

		UUID speakerAsset = assetProvisioning.createAssetIfMissing(new SeedAsset(
			guitarId, "Loa kéo Acoustic JBL PartyBox", "AUDIO_LIGHTING", 8_500_000L, "Phòng kho B105 – Kệ A",
			longId, "Kèm 2 dây nguồn và túi bảo vệ, dùng cho sự kiện ngoài trời.",
			2, 0, 0, 0, anh, "Nguyễn Minh Anh", clock.dayAt(-110, 10)));
		context.putAsset(SeedKeys.ASSET_SPEAKER, speakerAsset);

		UUID micAsset = assetProvisioning.createAssetIfMissing(new SeedAsset(
			guitarId, "Micro không dây Shure BLX24", "AUDIO_LIGHTING", 2_200_000L, "Phòng kho B105 – Hộp thiết bị",
			longId, "Micro cho MC và ca sĩ acoustic, có pin sạc dự phòng.",
			4, 1, 1, 0, longId, "Bùi Đức Long", clock.dayAt(-100, 14)));
		context.putAsset(SeedKeys.ASSET_MIC, micAsset);

		UUID cameraAsset = assetProvisioning.createAssetIfMissing(new SeedAsset(
			guitarId, "Máy ảnh Sony Alpha A6400 + Lens 18-135", "ELECTRONICS", 22_000_000L, "Tủ chống ẩm Ban Truyền thông",
			linh, "Dùng chụp ảnh sự kiện và quay video recap.",
			1, 0, 0, 0, anh, "Nguyễn Minh Anh", clock.dayAt(-95, 15)));
		context.putAsset(SeedKeys.ASSET_CAMERA, cameraAsset);

		assetProvisioning.createAssetIfMissing(new SeedAsset(
			guitarId, "Chân đàn & Giá để bản nhạc gấp gọn", "FURNITURE", 280_000L, "Phòng kho B105 – Kệ B",
			khoa, "Khung thép sơn tĩnh điện, dễ mang theo khi busking.",
			8, 0, 0, 1, longId, "Bùi Đức Long", clock.dayAt(-90, 9)));

		assetProvisioning.createAssetIfMissing(new SeedAsset(
			guitarId, "Trống Cajon Gỗ Birch", "INSTRUMENT", 1_650_000L, "Phòng kho B105 – Tủ 2",
			kiet, "Kèm bao da chống sốc.",
			2, 0, 0, 0, longId, "Bùi Đức Long", clock.dayAt(-85, 11)));

		UUID winterId = context.findEvent(SeedKeys.EVENT_WINTER).orElse(null);
		UUID todaySessionId = context.findSession(SeedKeys.SESSION_TODAY).orElse(null);
		UUID buskingId = context.findEvent(SeedKeys.EVENT_BUSKING).orElse(null);

		// 1. ON_LOAN gắn EVENT (Đêm nhạc Mùa Đông)
		assetProvisioning.addLoanIfMissing(new SeedLoan(
			guitarId, speakerAsset, "Loa kéo Acoustic JBL PartyBox", bao, "Trần Quốc Bảo", 1,
			"Mượn tập duyệt sân khấu cho Đêm nhạc Acoustic Mùa Đông 2026.",
			clock.day(-1), clock.day(15), "ON_LOAN", clock.dayAt(-3, 9),
			longId, clock.dayAt(-2, 14), null, null, null, null, null, null, null,
			winterId != null ? "EVENT" : null, winterId,
			winterId != null ? "Đêm nhạc Acoustic Mùa Đông 2026" : null, null));

		// 2. ON_LOAN QUÁ HẠN (để test cảnh báo quá hạn mượn tài sản!)
		assetProvisioning.addLoanIfMissing(new SeedLoan(
			guitarId, guitarAsset, "Đàn Guitar Acoustic Yamaha F310", kiet, "Lý Tuấn Kiệt", 1,
			"Mượn luyện tập tiết mục fingerstyle tại ký túc xá.",
			clock.day(-10), clock.day(-2), "ON_LOAN", clock.dayAt(-11, 10),
			longId, clock.dayAt(-10, 8), null, null, null, null, null, null, null,
			null, null, null, null));

		// 3. PENDING gắn SESSION (chờ duyệt)
		assetProvisioning.addLoanIfMissing(new SeedLoan(
			guitarId, guitarAsset, "Đàn Guitar Acoustic Yamaha F310", ha, "Lê Thu Hà", 2,
			"Mượn cho nhóm thành viên mới tập ghép bài tại buổi sinh hoạt tuần 12.",
			clock.day(0), clock.day(1), "PENDING", clock.dayAt(-1, 18),
			null, null, null, null, null, null, null, null, null,
			todaySessionId != null ? "SESSION" : null, todaySessionId,
			todaySessionId != null ? "Sinh hoạt tuần 12 – Tổng duyệt tiết mục Đêm nhạc" : null, null));

		// 4. RETURNED có 1 chiếc hỏng -> gắn vào sự cố DAMAGED
		UUID returnedLoanId = assetProvisioning.addLoanIfMissing(new SeedLoan(
			guitarId, micAsset, "Micro không dây Shure BLX24", nam, "Đỗ Nhật Nam", 2,
			"Mượn cho buổi Busking Phố đi bộ gây quỹ sách.",
			clock.day(-4), clock.day(-2), "RETURNED", clock.dayAt(-6, 15),
			longId, clock.dayAt(-5, 9), null, longId, clock.dayAt(-2, 18),
			1, 1, 0, "1 micro hoạt động tốt, 1 micro bị rè đầu thu do va đập nhẹ khi thu dọn.",
			buskingId != null ? "EVENT" : null, buskingId,
			buskingId != null ? "Busking Phố đi bộ gây quỹ sách" : null, null));

		// 5. REJECTED
		assetProvisioning.addLoanIfMissing(new SeedLoan(
			guitarId, cameraAsset, "Máy ảnh Sony Alpha A6400 + Lens 18-135", khoa, "Phan Anh Khoa", 1,
			"Mượn chụp ảnh cá nhân cuối tuần.",
			clock.day(2), clock.day(3), "REJECTED", clock.dayAt(-4, 19),
			linh, clock.dayAt(-3, 9), "Máy ảnh ưu tiên phục vụ các hoạt động chính thức của CLB.",
			null, null, null, null, null, null, null, null, null, null));

		// 6. WITHDRAWN
		assetProvisioning.addLoanIfMissing(new SeedLoan(
			guitarId, speakerAsset, "Loa kéo Acoustic JBL PartyBox", ha, "Lê Thu Hà", 1,
			"Dự kiến mượn cho buổi tập nhóm nhưng đã mượn được phòng có sẵn loa.",
			clock.day(5), clock.day(6), "WITHDRAWN", clock.dayAt(-3, 20),
			null, null, null, null, null, null, null, null, null, null, null, null, clock.dayAt(-2, 10)));

		// Sự cố tài sản (DAMAGED + LOST)
		assetProvisioning.addIncidentIfMissing(new SeedIncident(
			guitarId, micAsset, "Micro không dây Shure BLX24", returnedLoanId, nam, "Đỗ Nhật Nam",
			"DAMAGED", 1, "Micro bị rè tín hiệu và móp nhẹ lưới bảo vệ sau buổi busking.",
			"REPAIR", "Đã gửi cửa hàng âm thanh bảo hành thay đầu thu, dự kiến lấy lại sau 5 ngày.",
			longId, "Bùi Đức Long", clock.dayAt(-2, 18, 30)));

		assetProvisioning.addIncidentIfMissing(new SeedIncident(
			guitarId, micAsset, "Micro không dây Shure BLX24", null, null, null,
			"LOST", 1, "Thất lạc 1 tay micro dự phòng trong đợt kiểm kê cuối học kỳ trước.",
			"RECORD", "Đã lập biên bản kiểm kê và điều chỉnh số lượng tồn kho.",
			anh, "Nguyễn Minh Anh", clock.dayAt(-35, 16)));
	}

	private void seedOtherClubAssets(SeedContext context) {
		context.findClub(SeedKeys.CLUB_ENGLISH).ifPresent(englishId -> {
			UUID tu = context.account(SeedKeys.EMAIL_TU);
			assetProvisioning.createAssetIfMissing(new SeedAsset(
				englishId, "Bộ bấm giờ & Chuông tranh biện", "ELECTRONICS", 650_000L, "Phòng CLB A301",
				tu, "Dùng cho các vòng thi Hùng biện Tiếng Anh.",
				2, 0, 0, 0, tu, "Châu Minh Tú", clock.dayAt(-80, 9)));
		});
		context.findClub(SeedKeys.CLUB_VOLUNTEER).ifPresent(volId -> {
			UUID tam = context.account(SeedKeys.EMAIL_TAM);
			assetProvisioning.createAssetIfMissing(new SeedAsset(
				volId, "Áo đồng phục Tình nguyện Xanh", "COSTUME", 120_000L, "Kho Đội Tình nguyện",
				tam, "Áo xanh tình nguyện dùng chung khi ra quân chiến dịch.",
				30, 0, 0, 0, tam, "Dương Thanh Tâm", clock.dayAt(-150, 8)));
		});
	}

}
