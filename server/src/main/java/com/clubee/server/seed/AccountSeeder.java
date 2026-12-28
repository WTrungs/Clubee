package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.account.api.NewAccount.Kind;
import com.clubee.server.modules.account.api.StudentInfo;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class AccountSeeder {

	private static final Logger log = LoggerFactory.getLogger(AccountSeeder.class);

	private static final int PASSWORD_MIN_LENGTH = 8;

	private static final int PASSWORD_MAX_BYTES = 72;

	private static final List<String> STUDENT_FACULTIES = List.of("se", "cs", "is", "ce", "nc", "ie");

	private static final List<String> STUDENT_CLASSES = List.of("KTPM", "KHMT", "HTTT", "KTMT", "MMTT", "KHDL");

	private static final List<DemoAccount> ACCOUNTS = List.of(
		member(SeedKeys.EMAIL_ANH, "Nguyễn Minh Anh", 0),
		member(SeedKeys.EMAIL_BAO, "Trần Quốc Bảo", 1),
		member(SeedKeys.EMAIL_HA, "Lê Thu Hà", 2),
		member(SeedKeys.EMAIL_HUY, "Phạm Gia Huy", 3),
		member(SeedKeys.EMAIL_MAI, "Võ Ngọc Mai", 4),
		member(SeedKeys.EMAIL_LINH, "Đặng Khánh Linh", 5),
		member(SeedKeys.EMAIL_LONG, "Bùi Đức Long", 6),
		member(SeedKeys.EMAIL_VY, "Hoàng Thảo Vy", 7),
		member(SeedKeys.EMAIL_NAM, "Đỗ Nhật Nam", 8),
		member(SeedKeys.EMAIL_TRAM, "Ngô Bảo Trâm", 9),
		member(SeedKeys.EMAIL_KIET, "Lý Tuấn Kiệt", 10),
		member(SeedKeys.EMAIL_YEN, "Trịnh Hải Yến", 11),
		member(SeedKeys.EMAIL_KHOA, "Phan Anh Khoa", 12),
		member(SeedKeys.EMAIL_THAO, "Mai Phương Thảo", 13),
		member(SeedKeys.EMAIL_TU, "Châu Minh Tú", 14),
		member(SeedKeys.EMAIL_TAM, "Dương Thanh Tâm", 15),
		member(SeedKeys.EMAIL_SON, "Tạ Hồng Sơn", 16),
		member(SeedKeys.EMAIL_NGOC, "Kha Bảo Ngọc", 17),
		member(SeedKeys.EMAIL_HIEU, "Lương Trung Hiếu", 18),
		member(SeedKeys.EMAIL_QUAN, "Trương Minh Quân", 19),
		member(SeedKeys.EMAIL_PHUONG, "Lâm Thu Phương", 20),
		member(SeedKeys.EMAIL_DAT, "Hồ Tấn Đạt", 21),
		new DemoAccount(SeedKeys.EMAIL_ADMIN, "Quản trị hệ thống", Kind.ADMIN, null, null, -1, 9, null),
		new DemoAccount(SeedKeys.EMAIL_KHANH, "Vương Gia Khánh", Kind.LOCKED_USER, null, null, -90, 21,
			student(22)),
		new DemoAccount(SeedKeys.EMAIL_LAN, "Tô Ngọc Lan", Kind.UNVERIFIED_USER, null, null, null, 0,
			student(23)));

	private final AccountProvisioning accountProvisioning;

	private final SeedClock seedClock;

	private final String password;

	@Autowired
	public AccountSeeder(AccountProvisioning accountProvisioning, SeedClock seedClock,
		@Value("${clubee.seed.password:}") String password) {
		this.accountProvisioning = accountProvisioning;
		this.seedClock = seedClock;
		this.password = password;
	}

	public AccountSeeder(AccountProvisioning accountProvisioning, String password) {
		this(accountProvisioning, new SeedClock(Clock.systemUTC()), password);
	}

	public void seed() {
		seed(new SeedContext());
	}

	public boolean seed(SeedContext context) {
		if (password.isBlank()) {
			log.warn("Bỏ qua seed tài khoản vì chưa đặt DEMO_PASSWORD");
			return false;
		}
		if (password.length() < PASSWORD_MIN_LENGTH
			|| password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
			throw new IllegalStateException("DEMO_PASSWORD phải có ít nhất 8 ký tự và tối đa 72 byte");
		}
		long created = 0;
		for (DemoAccount account : ACCOUNTS) {
			Instant lastLogin = account.lastLoginOffsetDays() == null ? null
				: seedClock.dayAt(account.lastLoginOffsetDays(), account.lastLoginHour());
			if (accountProvisioning.createIfMissing(new NewAccount(account.email(), account.fullName(), password,
				account.kind(), account.phone(), account.birthDate(), lastLogin, account.studentInfo()))) {
				created++;
			}
			accountProvisioning.findIdByEmail(account.email())
				.ifPresent(id -> context.putAccount(account.email(), id));
		}
		log.info("Seed tài khoản: tạo mới {}/{}", created, ACCOUNTS.size());
		return true;
	}

	private static DemoAccount member(String email, String fullName, int index) {
		String phone = String.format("0900000%03d", 101 + index);
		LocalDate birthDate = LocalDate.of(2003 + (index % 4), 1 + (index % 12), 5 + (index % 20));
		int lastLoginOffset = SeedKeys.EMAIL_TAM.equals(email) ? -45 : -(index % 6);
		int lastLoginHour = SeedKeys.EMAIL_TAM.equals(email) ? 20 : 8 + (index % 10);
		return new DemoAccount(email, fullName, Kind.ACTIVE_USER, phone, birthDate, lastLoginOffset, lastLoginHour,
			student(index));
	}

	private static StudentInfo student(int index) {
		int faculty = index % STUDENT_CLASSES.size();
		return new StudentInfo(String.format("2600%04d", 1 + index), "f-" + STUDENT_FACULTIES.get(faculty), null,
			STUDENT_CLASSES.get(faculty) + "2023." + (1 + index / STUDENT_CLASSES.size() % 2));
	}

	private record DemoAccount(
		String email,
		String fullName,
		Kind kind,
		String phone,
		LocalDate birthDate,
		Integer lastLoginOffsetDays,
		int lastLoginHour,
		StudentInfo studentInfo) {
	}

}
