package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.account.api.StudentInfo;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountSeederTest {

	@Mock
	private AccountProvisioning accountProvisioning;

	@Test
	void seedsEveryDemoAccountOnce() {
		new AccountSeeder(accountProvisioning, "matkhau123").seed();

		ArgumentCaptor<NewAccount> accounts = ArgumentCaptor.forClass(NewAccount.class);
		verify(accountProvisioning, times(25)).createIfMissing(accounts.capture());
		assertThat(accounts.getAllValues()).extracting(NewAccount::email).doesNotHaveDuplicates();
		assertThat(accounts.getAllValues()).extracting(NewAccount::rawPassword).containsOnly("matkhau123");
		assertThat(accounts.getAllValues().stream()
			.map(NewAccount::kind)
			.collect(Collectors.groupingBy(Function.identity(), Collectors.counting())))
			.containsEntry(NewAccount.Kind.ACTIVE_USER, 22L)
			.containsEntry(NewAccount.Kind.ADMIN, 1L)
			.containsEntry(NewAccount.Kind.LOCKED_USER, 1L)
			.containsEntry(NewAccount.Kind.UNVERIFIED_USER, 1L);
		assertThat(accounts.getAllValues().stream()
			.map(NewAccount::studentInfo)
			.filter(Objects::nonNull)
			.map(StudentInfo::studentId))
			.isNotEmpty()
			.doesNotHaveDuplicates()
			.allMatch(studentId -> studentId.matches("2600\\d{4}"));
		assertThat(accounts.getAllValues())
			.filteredOn(account -> account.kind() == NewAccount.Kind.ADMIN)
			.extracting(NewAccount::studentInfo)
			.containsOnlyNulls();
	}

	@Test
	void skipsWhenPasswordIsBlank() {
		new AccountSeeder(accountProvisioning, "  ").seed();

		verifyNoInteractions(accountProvisioning);
	}

	@ParameterizedTest
	@ValueSource(strings = { "ngan123", "ắắắắắắắắắắắắắắắắắắắắắắắắắ" })
	void rejectsPasswordOutsideLimits(String password) {
		AccountSeeder seeder = new AccountSeeder(accountProvisioning, password);

		assertThatThrownBy(seeder::seed).isInstanceOf(IllegalStateException.class);
		verifyNoInteractions(accountProvisioning);
	}

}
