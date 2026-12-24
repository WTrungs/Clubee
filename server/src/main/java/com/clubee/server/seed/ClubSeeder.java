package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import com.clubee.server.modules.file.api.FileCategory;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class ClubSeeder {

	private static final Logger log = LoggerFactory.getLogger(ClubSeeder.class);

	private static final String GUITAR_RULES = String.join("\n",
		"Tham gia ít nhất 3 buổi sinh hoạt mỗi tháng.",
		"Giữ gìn nhạc cụ chung, mượn và trả đúng hẹn.",
		"Tôn trọng thành viên và khán giả trong mọi buổi diễn.");

	private static final List<DemoClub> CLUBS = List.of(
		new DemoClub(SeedKeys.CLUB_GUITAR, SeedKeys.EMAIL_ANH,
			new NewClub("CLB Guitar Sinh viên", "GSV", "Âm nhạc",
				"Nơi những bạn yêu guitar cùng tập luyện, biểu diễn và tổ chức các đêm nhạc gây quỹ.",
				LocalDate.of(2016, 9, 15), "guitar.gsv@demo.test", null, "https://example.com/clb-guitar",
				GUITAR_RULES, true, true, true),
			"clubs/guitarLogo.jpg", "clubs/guitarCover.jpg"),
		new DemoClub(SeedKeys.CLUB_ENGLISH, SeedKeys.EMAIL_TU,
			new NewClub("CLB Tiếng Anh Giao tiếp", "ECC", "Ngoại ngữ",
				"Sinh hoạt nói tiếng Anh hằng tuần, tổ chức cuộc thi hùng biện và trại hè ngoại ngữ.",
				LocalDate.of(2014, 3, 1), "ecc@demo.test", null, null, "", false, true, true),
			"clubs/englishLogo.jpg", "clubs/englishCover.jpg"),
		new DemoClub(SeedKeys.CLUB_VOLUNTEER, SeedKeys.EMAIL_TAM,
			new NewClub("Đội Tình nguyện Xanh", "ĐTN", "Tình nguyện",
				"Các chiến dịch môi trường, hiến máu và mùa hè tình nguyện cho cộng đồng.",
				LocalDate.of(2012, 5, 19), null, null, null, "", true, false, false),
			"clubs/volunteerLogo.jpg", "clubs/volunteerCover.jpg"));

	private final AccountProvisioning accountProvisioning;

	private final ClubProvisioning clubProvisioning;

	private final SeedMediaLoader mediaLoader;

	@Autowired
	public ClubSeeder(AccountProvisioning accountProvisioning, ClubProvisioning clubProvisioning,
		SeedMediaLoader mediaLoader) {
		this.accountProvisioning = accountProvisioning;
		this.clubProvisioning = clubProvisioning;
		this.mediaLoader = mediaLoader;
	}

	public ClubSeeder(AccountProvisioning accountProvisioning, ClubProvisioning clubProvisioning) {
		this(accountProvisioning, clubProvisioning, null);
	}

	public void seed() {
		seed(new SeedContext());
	}

	public void seed(SeedContext context) {
		long created = CLUBS.stream()
			.filter(demo -> create(demo, context))
			.count();
		log.info("Seed CLB: tạo mới {}/{}", created, CLUBS.size());
	}

	private boolean create(DemoClub demo, SeedContext context) {
		Optional<UUID> founderId = context.findAccount(demo.founderEmail())
			.or(() -> accountProvisioning.findIdByEmail(demo.founderEmail()));
		if (founderId.isEmpty()) {
			log.warn("Bỏ qua CLB mẫu {} vì chưa có tài khoản sáng lập", demo.club().name());
			return false;
		}
		boolean created = clubProvisioning.createIfMissing(founderId.get(), demo.club());
		clubProvisioning.findIdByName(demo.club().name()).ifPresent(clubId -> {
			context.putClub(demo.key(), clubId);
			attachDemoImages(clubId, founderId.get(), demo);
		});
		return created;
	}

	private void attachDemoImages(UUID clubId, UUID founderId, DemoClub demo) {
		if (mediaLoader == null) {
			return;
		}
		UUID logoId = clubProvisioning.hasLogo(clubId) ? null
			: mediaLoader.uploadMedia(FileCategory.CLUB_LOGO, founderId, demo.logoPath()).orElse(null);
		UUID coverId = clubProvisioning.hasCover(clubId) ? null
			: mediaLoader.uploadMedia(FileCategory.CLUB_COVER, founderId, demo.coverPath()).orElse(null);
		if (logoId != null || coverId != null) {
			clubProvisioning.attachImages(clubId, logoId, coverId);
		}
	}

	private record DemoClub(String key, String founderEmail, NewClub club, String logoPath, String coverPath) {
	}

}
