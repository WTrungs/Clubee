package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccountDirectoryServiceTest {

	@Mock
	private AccountRepository accountRepository;

	@Test
	void namesOfReturnsKnownAccountsOnly() {
		Account an = account("an@example.com", "Nguyễn An");
		UUID unknown = UUID.randomUUID();
		List<UUID> ids = List.of(an.getId(), unknown);
		when(accountRepository.findByIdIn(ids)).thenReturn(List.of(an));

		Map<UUID, PersonName> names = new AccountDirectoryService(accountRepository).namesOf(ids);

		assertThat(names).containsExactly(Map.entry(an.getId(), new PersonName(an.getId(), "Nguyễn An")));
	}

	@Test
	void administratorLookupRequiresActiveAdministratorAccount() {
		Account admin = account("admin@example.test", "Quản trị thử nghiệm");
		ReflectionTestUtils.setField(admin, "accountType", com.clubee.server.modules.account.entity.AccountType.ADMIN);
		admin.activate();
		when(accountRepository.findById(admin.getId())).thenReturn(java.util.Optional.of(admin));
		var service = new AccountDirectoryService(accountRepository);
		assertThat(service.isActiveAdministrator(admin.getId())).isTrue();
		admin.lock();
		assertThat(service.isActiveAdministrator(admin.getId())).isFalse();
		admin.unlock();
		ReflectionTestUtils.setField(admin, "accountType", com.clubee.server.modules.account.entity.AccountType.USER);
		assertThat(service.isActiveAdministrator(admin.getId())).isFalse();
	}

	@Test
	void emptyInputSkipsQuery() {
		assertThat(new AccountDirectoryService(accountRepository).namesOf(List.of())).isEmpty();
		verifyNoInteractions(accountRepository);
	}

	private static Account account(String email, String fullName) {
		Account account = Account.register(email, fullName, "hash");
		ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
		return account;
	}

}
