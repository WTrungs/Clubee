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
