package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.service.AccountService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "clubee.seed.password=matkhau123")
@ActiveProfiles("dev")
@Import(TestcontainersConfig.class)
class SeedRunnerIT {

	@Autowired
	private SeedRunner seedRunner;

	@Autowired
	private AccountService accountService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void seedsAccountsAndClubsOnStartupWithoutDuplicates() {
		assertThat(countAccounts()).isEqualTo(25);
		assertThat(countClubs()).isEqualTo(3);

		seedRunner.run(new DefaultApplicationArguments());

		assertThat(countAccounts()).isEqualTo(25);
		assertThat(countClubs()).isEqualTo(3);
		assertThat(foundersByClub()).containsExactlyInAnyOrder(
			"CLB Guitar Sinh viên: anh.nguyen@demo.test",
			"CLB Tiếng Anh Giao tiếp: bao.tran@demo.test",
			"Đội Tình nguyện Xanh: ha.le@demo.test");
		assertThat(runningTermsPerClub()).containsExactly(1, 1, 1);
		assertThat(accountService.authenticate("anh.nguyen@demo.test", "matkhau123").getAccountType())
			.isEqualTo(AccountType.USER);
		assertThat(accountService.authenticate("admin@demo.test", "matkhau123").getAccountType())
			.isEqualTo(AccountType.ADMIN);
		assertLoginError("khanh.vuong@demo.test", ErrorCode.ACCOUNT_LOCKED);
		assertLoginError("lan.to@demo.test", ErrorCode.EMAIL_NOT_VERIFIED);
	}

	private Integer countAccounts() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM account", Integer.class);
	}

	private Integer countClubs() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM club", Integer.class);
	}

	private List<String> foundersByClub() {
		return jdbcTemplate.queryForList("""
			SELECT c.name || ': ' || a.email
			FROM club c
			JOIN membership m ON m.club_id = c.id
			JOIN position_assignment p ON p.club_id = c.id AND p.account_id = m.account_id AND p.role = 'PRESIDENT'
			JOIN account a ON a.id = m.account_id
			""", String.class);
	}

	private List<Integer> runningTermsPerClub() {
		return jdbcTemplate.queryForList("""
			SELECT COUNT(t.id)
			FROM club c
			LEFT JOIN term t ON t.club_id = c.id AND t.status = 'RUNNING'
			GROUP BY c.id
			""", Integer.class);
	}

	private void assertLoginError(String email, ErrorCode expected) {
		assertThatThrownBy(() -> accountService.authenticate(email, "matkhau123"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

}
