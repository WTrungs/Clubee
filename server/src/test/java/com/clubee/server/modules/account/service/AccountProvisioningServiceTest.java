package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccountProvisioningServiceTest {

	private static final String PASSWORD = "matkhau123";

	@Mock
	private AccountRepository accountRepository;

	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

	private AccountProvisioningService service;

	@BeforeEach
	void setUp() {
		service = new AccountProvisioningService(accountRepository, passwordEncoder);
	}

	@ParameterizedTest
	@CsvSource({
		"ACTIVE_USER, ACTIVE, USER",
		"ADMIN, ACTIVE, ADMIN",
		"LOCKED_USER, LOCKED, USER",
		"UNVERIFIED_USER, PENDING_VERIFICATION, USER"
	})
	void createsAccountWithHashedPassword(NewAccount.Kind kind, AccountStatus status, AccountType type) {
		boolean created = service.createIfMissing(new NewAccount(" An@Example.COM ", " Nguyễn An ", PASSWORD, kind));

		ArgumentCaptor<Account> saved = ArgumentCaptor.forClass(Account.class);
		verify(accountRepository).saveAndFlush(saved.capture());
		assertThat(created).isTrue();
		assertThat(saved.getValue().getEmail()).isEqualTo("an@example.com");
		assertThat(saved.getValue().getFullName()).isEqualTo("Nguyễn An");
		assertThat(saved.getValue().getStatus()).isEqualTo(status);
		assertThat(saved.getValue().getAccountType()).isEqualTo(type);
		assertThat(saved.getValue().getPasswordHash()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
	}

	@Test
	void lockKeepsUnverifiedAccountPending() {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");

		account.lock();

		assertThat(account.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
	}

	@Test
	void findsIdByNormalizedEmail() {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");
		UUID id = UUID.randomUUID();
		ReflectionTestUtils.setField(account, "id", id);
		when(accountRepository.findByEmailIgnoreCase("an@example.com")).thenReturn(Optional.of(account));

		assertThat(service.findIdByEmail(" An@Example.COM ")).contains(id);
	}

	@Test
	void findsNothingForUnknownEmail() {
		when(accountRepository.findByEmailIgnoreCase("an@example.com")).thenReturn(Optional.empty());

		assertThat(service.findIdByEmail("an@example.com")).isEmpty();
	}

	@Test
	void skipsExistingEmail() {
		when(accountRepository.findByEmailIgnoreCase("an@example.com"))
			.thenReturn(Optional.of(Account.register("an@example.com", "Nguyễn An", "hash")));

		boolean created = service.createIfMissing(
			new NewAccount("an@example.com", "Nguyễn An", PASSWORD, NewAccount.Kind.ACTIVE_USER));

		assertThat(created).isFalse();
		verify(accountRepository, never()).saveAndFlush(any());
	}

	@Test
	void leavesStudentInfoBlankWhenTheStudentIdIsAlreadyUsed() {
		when(accountRepository.existsByStudentIdIgnoreCase("23520001")).thenReturn(true);

		boolean created = service.createIfMissing(new NewAccount("an@example.com", "Nguyễn An", PASSWORD,
			NewAccount.Kind.ACTIVE_USER, null, null, null, new StudentInfo("23520001", "f-se", null, "KTPM2023.1")));

		ArgumentCaptor<Account> saved = ArgumentCaptor.forClass(Account.class);
		verify(accountRepository).saveAndFlush(saved.capture());
		assertThat(created).isTrue();
		assertThat(saved.getValue().getStudentId()).isNull();
	}

	@Test
	void fillsStudentInfoOfExistingAccountOnce() {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");
		when(accountRepository.findByEmailIgnoreCase("an@example.com")).thenReturn(Optional.of(account));
		NewAccount seeded = new NewAccount("an@example.com", "Nguyễn An", PASSWORD, NewAccount.Kind.ACTIVE_USER, null,
			null, null, new StudentInfo("23520001", "f-se", null, "KTPM2023.1"));

		assertThat(service.createIfMissing(seeded)).isFalse();
		assertThat(service.createIfMissing(seeded)).isFalse();

		assertThat(account.getStudentId()).isEqualTo("23520001");
		verify(accountRepository).saveAndFlush(account);
	}

}
