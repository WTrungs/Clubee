package com.clubee.server.seed;

import com.clubee.server.modules.document.api.DocumentProvisioning;
import com.clubee.server.modules.document.api.DocumentProvisioning.SeedDocument;
import com.clubee.server.modules.file.api.FileCategory;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DocumentSeeder {

	private static final Logger log = LoggerFactory.getLogger(DocumentSeeder.class);

	private final DocumentProvisioning documentProvisioning;

	private final SeedMediaLoader mediaLoader;

	private final SeedClock clock;

	public DocumentSeeder(DocumentProvisioning documentProvisioning, SeedMediaLoader mediaLoader, SeedClock clock) {
		this.documentProvisioning = documentProvisioning;
		this.mediaLoader = mediaLoader;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		int created = 0;
		UUID guitarId = context.findClub(SeedKeys.CLUB_GUITAR).orElse(null);
		if (guitarId != null) {
			UUID anh = context.account(SeedKeys.EMAIL_ANH);
			UUID linh = context.account(SeedKeys.EMAIL_LINH);
			UUID bao = context.account(SeedKeys.EMAIL_BAO);
			UUID mai = context.account(SeedKeys.EMAIL_MAI);
			UUID term2026 = context.findTerm(SeedKeys.TERM_GUITAR_2026).orElse(null);

			// 1. Tài liệu CLB công khai nội bộ (có 2 phiên bản!)
			UUID handbookId = seedDoc(guitarId, "Nội quy & Sổ tay Thành viên CLB Guitar Sinh viên",
				"Quy định sinh hoạt, mượn trả nhạc cụ, tính điểm đóng góp và khen thưởng cuối học kỳ.",
				"CLUB", guitarId, "CLB Guitar Sinh viên", term2026, "Nhiệm kỳ 2026–2027", "CLUB",
				anh, "Nguyễn Minh Anh", "so-tay-thanh-vien-v1.txt",
				"SỔ TAY THÀNH VIÊN CLB GUITAR SINH VIÊN (Bản 1.0)\n1. Sinh hoạt tối thứ Tư hằng tuần.\n2. Bảo quản nhạc cụ chung.",
				"Phát hành bản đầu tiên đầu nhiệm kỳ.", -55, List.of("noi-quy", "so-tay"));
			if (handbookId != null) {
				created++;
				String v2Text = "SỔ TAY THÀNH VIÊN CLB GUITAR SINH VIÊN (Bản 2.0)\n1. Sinh hoạt tối thứ Tư hằng tuần.\n2. Bảo quản nhạc cụ và đăng ký mượn trên hệ thống Clubee.\n3. Áp dụng bảng điểm đóng góp mới từ tháng này.";
				mediaLoader.uploadTextDocument(FileCategory.DOCUMENT, anh, "so-tay-thanh-vien-v2.txt", v2Text)
					.ifPresent(v2FileId -> documentProvisioning.addVersion(handbookId, guitarId, v2FileId,
						"so-tay-thanh-vien-v2.txt", v2Text.getBytes(StandardCharsets.UTF_8).length, "text/plain",
						"Cập nhật quy định mượn tài sản theo chương trình và bảng điểm đóng góp mới.",
						anh, "Nguyễn Minh Anh", clock.dayAt(-20, 10), List.of("noi-quy", "so-tay")));
			}

			// 2. Tài liệu riêng Ban Truyền thông (visibility OWNER)
			UUID mediaDept = context.findDepartment(SeedKeys.DEPT_MEDIA).orElse(null);
			if (mediaDept != null && seedDoc(guitarId, "Hướng dẫn Bộ nhận diện & Template Truyền thông",
				"Quy chuẩn logo, mã màu thương hiệu và bố cục đăng bài fanpage cho Ban Truyền thông.",
				"DEPARTMENT", mediaDept, "Truyền thông", term2026, "Nhiệm kỳ 2026–2027", "OWNER",
				linh, "Đặng Khánh Linh", "brand-guideline-gsv.txt",
				"BRAND GUIDELINE GSV\n- Font chữ: Be Vietnam Pro\n- Màu nhấn: Vàng hổ phách & Xanh navy\n- Luôn chèn logo ở góc phải trên.",
				"Ban hành bộ quy chuẩn truyền thông.", -30, List.of("truyen-thong", "thiet-ke")) != null) {
				created++;
			}

			// 3. Tài liệu gắn Sự kiện Đêm nhạc Mùa Đông (visibility CLUB)
			UUID winterId = context.findEvent(SeedKeys.EVENT_WINTER).orElse(null);
			if (winterId != null && seedDoc(guitarId, "Kịch bản chi tiết Đêm nhạc Acoustic Mùa Đông 2026",
				"Timeline sân khấu, danh sách 14 tiết mục, lời dẫn MC song ngữ và sơ đồ kỹ thuật âm thanh.",
				"EVENT", winterId, "Đêm nhạc Acoustic Mùa Đông 2026", term2026, "Nhiệm kỳ 2026–2027", "CLUB",
				bao, "Trần Quốc Bảo", "kich-ban-dem-nhac-mua-dong.txt",
				"KỊCH BẢN ĐÊM NHẠC MÙA ĐÔNG 2026\n18:30 Đón khách & check-in QR\n19:00 Tiết mục mở màn\n20:15 Giao lưu song ngữ cùng CLB Tiếng Anh\n21:15 Bế mạc & cảm ơn.",
				"Bản kịch bản duyệt lần 1 cho BTC.", -6, List.of("su-kien", "kich-ban")) != null) {
				created++;
			}

			// 4. Tài liệu nội bộ Ban chủ nhiệm (visibility BOARD)
			if (seedDoc(guitarId, "Biên bản họp Ban chủ nhiệm & Kế hoạch ngân sách quý IV",
				"Tổng hợp phân bổ quỹ chung, hạn mức tạm ứng và định hướng sự kiện cuối năm.",
				"CLUB", guitarId, "CLB Guitar Sinh viên", term2026, "Nhiệm kỳ 2026–2027", "BOARD",
				mai, "Võ Ngọc Mai", "bien-ban-bcn-q4.txt",
				"BIÊN BẢN HỌP BAN CHỦ NHIỆM\n- Duyệt cấp 3.000.000đ cho Quỹ Đêm nhạc Mùa Đông.\n- Thống nhất mức đóng quỹ HK1 là 100.000đ/thành viên.",
				"Lưu trữ biên bản họp BCN.", -15, List.of("tai-chinh", "bien-ban")) != null) {
				created++;
			}
		}

		UUID englishId = context.findClub(SeedKeys.CLUB_ENGLISH).orElse(null);
		if (englishId != null) {
			UUID ha = context.account(SeedKeys.EMAIL_HA);
			UUID termEn = context.findTerm(SeedKeys.TERM_ENGLISH_2026).orElse(null);
			if (seedDoc(englishId, "Bộ chủ đề & Tiêu chí chấm điểm Hùng biện 2026",
				"Danh sách 10 chủ đề vòng sơ loại và thang điểm phát âm, lập luận, phong thái.",
				"CLUB", englishId, "CLB Tiếng Anh Giao tiếp", termEn, "Nhiệm kỳ 2026", "CLUB",
				ha, "Lê Thu Hà", "rubric-hung-bien-2026.txt",
				"ENGLISH SPEAKING CONTEST 2026 RUBRIC\n- Content & Argument: 40%\n- Fluency & Pronunciation: 35%\n- Stage Presence & Q&A: 25%",
				"Công bố thể lệ và tiêu chí chấm điểm.", -10, List.of("hung-bien", "hoc-thuat")) != null) {
				created++;
			}
		}
		log.info("Seed tài liệu CLB: tạo mới {} tài liệu", created);
	}

	private UUID seedDoc(UUID clubId, String title, String description, String ownerType, UUID ownerId,
		String ownerName, UUID termId, String termName, String visibility, UUID createdBy, String createdByName,
		String fileName, String content, String v1Note, int offsetDays, List<String> tags) {
		if (documentProvisioning.exists(clubId, title)) {
			return null;
		}
		Optional<UUID> fileId = mediaLoader.uploadTextDocument(FileCategory.DOCUMENT, createdBy, fileName, content);
		if (fileId.isEmpty()) {
			return null;
		}
		long size = content.getBytes(StandardCharsets.UTF_8).length;
		return documentProvisioning.createDocumentIfMissing(new SeedDocument(
			clubId, title, description, ownerType, ownerId, ownerName, termId, termName, visibility,
			createdBy, createdByName, fileId.get(), fileName, size, "text/plain", v1Note,
			clock.dayAt(offsetDays, 10), tags));
	}

}
