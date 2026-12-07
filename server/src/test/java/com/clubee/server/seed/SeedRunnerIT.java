package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.service.AccountService;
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
	void seedsAccountsOnStartupWithoutDuplicates() {
		assertThat(countAccounts()).isEqualTo(25);

		seedRunner.run(new DefaultApplicationArguments());

		assertThat(countAccounts()).isEqualTo(25);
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

	private void assertLoginError(String email, ErrorCode expected) {
		assertThatThrownBy(() -> accountService.authenticate(email, "matkhau123"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

}
