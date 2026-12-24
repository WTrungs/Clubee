package com.clubee.server.seed;

import com.clubee.server.modules.org.api.OrgProvisioning;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DepartmentSeeder {

	private static final Logger log = LoggerFactory.getLogger(DepartmentSeeder.class);

	private final OrgProvisioning orgProvisioning;

	private final SeedClock clock;

	public DepartmentSeeder(OrgProvisioning orgProvisioning, SeedClock clock) {
		this.orgProvisioning = orgProvisioning;
		this.clock = clock;
	}

	public void seed(SeedContext context) {
		List<DeptSpec> specs = List.of(
			new DeptSpec(SeedKeys.DEPT_MEDIA, SeedKeys.CLUB_GUITAR, SeedKeys.TERM_GUITAR_2025,
				"Truyền thông", "Fanpage, poster, ảnh và video của CLB.", null, null),
			new DeptSpec(SeedKeys.DEPT_LOGISTICS, SeedKeys.CLUB_GUITAR, SeedKeys.TERM_GUITAR_2025,
				"Hậu cần", "Phòng tập, nhạc cụ, âm thanh và đi lại.", null, null),
			new DeptSpec(SeedKeys.DEPT_MUSIC, SeedKeys.CLUB_GUITAR, SeedKeys.TERM_GUITAR_2025,
				"Chuyên môn", "Dạy đàn, phối khí và tiết mục biểu diễn.", null, null),
			new DeptSpec(SeedKeys.DEPT_EXTERNAL, SeedKeys.CLUB_GUITAR, SeedKeys.TERM_GUITAR_2026,
				"Đối ngoại", "Liên hệ nhà tài trợ, CLB bạn và đơn vị đồng hành.", null, null),
			new DeptSpec(SeedKeys.DEPT_DESIGN, SeedKeys.CLUB_GUITAR, SeedKeys.TERM_GUITAR_2026,
				"Thiết kế", "Nhận diện, ấn phẩm in và trang trí sân khấu.", null, null),
			new DeptSpec(SeedKeys.DEPT_PHOTO, SeedKeys.CLUB_GUITAR, SeedKeys.TERM_GUITAR_2026,
				"Nhiếp ảnh", "Chụp ảnh các buổi sinh hoạt và sự kiện.",
				clock.day(-30), "Gộp vào ban Truyền thông cho gọn đầu mối."),
			new DeptSpec(SeedKeys.DEPT_EN_CONTENT, SeedKeys.CLUB_ENGLISH, SeedKeys.TERM_ENGLISH_2026,
				"Nội dung", "Chủ đề sinh hoạt, tài liệu luyện nói.", null, null),
			new DeptSpec(SeedKeys.DEPT_VOL_FIELD, SeedKeys.CLUB_VOLUNTEER, SeedKeys.TERM_VOLUNTEER_2025,
				"Hiện trường", "Tổ chức các chiến dịch tại địa phương.", null, null));

		int seeded = 0;
		for (DeptSpec spec : specs) {
			UUID clubId = context.findClub(spec.clubKey()).orElse(null);
			UUID termId = context.findTerm(spec.termKey()).orElse(null);
			if (clubId == null || termId == null) {
				continue;
			}
			UUID deptId = orgProvisioning.createDepartmentIfMissing(clubId, termId, spec.name(), spec.description(),
				spec.closedOn(), spec.closeReason());
			context.putDepartment(spec.key(), deptId);
			seeded++;
		}
		log.info("Seed ban chuyên môn: {} ban sẵn sàng", seeded);
	}

	private record DeptSpec(
		String key,
		String clubKey,
		String termKey,
		String name,
		String description,
		LocalDate closedOn,
		String closeReason) {
	}

}
