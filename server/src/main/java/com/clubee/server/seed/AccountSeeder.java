package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.account.api.NewAccount.Kind;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class AccountSeeder {

	private static final Logger log = LoggerFactory.getLogger(AccountSeeder.class);

	private static final int PASSWORD_MIN_LENGTH = 8;

	private static final int PASSWORD_MAX_BYTES = 72;

	private static final List<DemoAccount> ACCOUNTS = List.of(
		member("anh.nguyen@demo.test", "Nguyễn Minh Anh"),
		member("bao.tran@demo.test", "Trần Quốc Bảo"),
		member("ha.le@demo.test", "Lê Thu Hà"),
		member("huy.pham@demo.test", "Phạm Gia Huy"),
		member("mai.vo@demo.test", "Võ Ngọc Mai"),
		member("linh.dang@demo.test", "Đặng Khánh Linh"),
		member("long.bui@demo.test", "Bùi Đức Long"),
		member("vy.hoang@demo.test", "Hoàng Thảo Vy"),
		member("nam.do@demo.test", "Đỗ Nhật Nam"),
		member("tram.ngo@demo.test", "Ngô Bảo Trâm"),
		member("kiet.ly@demo.test", "Lý Tuấn Kiệt"),
		member("yen.trinh@demo.test", "Trịnh Hải Yến"),
		member("khoa.phan@demo.test", "Phan Anh Khoa"),
		member("thao.mai@demo.test", "Mai Phương Thảo"),
		member("tu.chau@demo.test", "Châu Minh Tú"),
		member("tam.duong@demo.test", "Dương Thanh Tâm"),
		member("son.ta@demo.test", "Tạ Hồng Sơn"),
		member("ngoc.kha@demo.test", "Kha Bảo Ngọc"),
		member("hieu.luong@demo.test", "Lương Trung Hiếu"),
		member("quan.truong@demo.test", "Trương Minh Quân"),
		member("phuong.lam@demo.test", "Lâm Thu Phương"),
		member("dat.ho@demo.test", "Hồ Tấn Đạt"),
		new DemoAccount("admin@demo.test", "Quản trị hệ thống", Kind.ADMIN),
		new DemoAccount("khanh.vuong@demo.test", "Vương Gia Khánh", Kind.LOCKED_USER),
		new DemoAccount("lan.to@demo.test", "Tô Ngọc Lan", Kind.UNVERIFIED_USER));

	private final AccountProvisioning accountProvisioning;

	private final String password;

	public AccountSeeder(AccountProvisioning accountProvisioning, @Value("${clubee.seed.password:}") String password) {
		this.accountProvisioning = accountProvisioning;
		this.password = password;
	}

	public void seed() {
		if (password.isBlank()) {
			log.warn("Bỏ qua seed tài khoản vì chưa đặt DEMO_PASSWORD");
			return;
		}
		if (password.length() < PASSWORD_MIN_LENGTH
			|| password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
			throw new IllegalStateException("DEMO_PASSWORD phải có ít nhất 8 ký tự và tối đa 72 byte");
		}
		long created = ACCOUNTS.stream()
			.filter(account -> accountProvisioning.createIfMissing(
				new NewAccount(account.email(), account.fullName(), password, account.kind())))
			.count();
		log.info("Seed tài khoản: tạo mới {}/{}", created, ACCOUNTS.size());
	}

	private static DemoAccount member(String email, String fullName) {
		return new DemoAccount(email, fullName, Kind.ACTIVE_USER);
	}

	private record DemoAccount(String email, String fullName, Kind kind) {
	}

}
