package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.club.api.NewClub;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class ClubSeeder {

	private static final Logger log = LoggerFactory.getLogger(ClubSeeder.class);

	private static final List<DemoClub> CLUBS = List.of(
		new DemoClub("anh.nguyen@demo.test", new NewClub("CLB Guitar Sinh viên", "GSV", "Âm nhạc",
			"Nơi những bạn yêu guitar cùng tập luyện, biểu diễn và tổ chức các đêm nhạc gây quỹ.")),
		new DemoClub("bao.tran@demo.test", new NewClub("CLB Tiếng Anh Giao tiếp", "ECC", "Ngoại ngữ",
			"Sinh hoạt nói tiếng Anh hằng tuần, tổ chức cuộc thi hùng biện và trại hè ngoại ngữ.")),
		new DemoClub("ha.le@demo.test", new NewClub("Đội Tình nguyện Xanh", "ĐTN", "Tình nguyện",
			"Các chiến dịch môi trường, hiến máu và mùa hè tình nguyện cho cộng đồng.")));

	private final AccountProvisioning accountProvisioning;

	private final ClubProvisioning clubProvisioning;

	public ClubSeeder(AccountProvisioning accountProvisioning, ClubProvisioning clubProvisioning) {
		this.accountProvisioning = accountProvisioning;
		this.clubProvisioning = clubProvisioning;
	}

	public void seed() {
		long created = CLUBS.stream()
			.filter(this::create)
			.count();
		log.info("Seed CLB: tạo mới {}/{}", created, CLUBS.size());
	}

	private boolean create(DemoClub demo) {
		Optional<UUID> founderId = accountProvisioning.findIdByEmail(demo.founderEmail());
		if (founderId.isEmpty()) {
			log.warn("Bỏ qua CLB mẫu {} vì chưa có tài khoản sáng lập", demo.club().name());
			return false;
		}
		return clubProvisioning.createIfMissing(founderId.get(), demo.club());
	}

	private record DemoClub(String founderEmail, NewClub club) {
	}

}
