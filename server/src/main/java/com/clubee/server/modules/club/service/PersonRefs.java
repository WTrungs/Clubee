package com.clubee.server.modules.club.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.dto.PersonRefResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class PersonRefs {

	private static final String MISSING_NAME = "Người dùng không còn tồn tại";

	private final AccountDirectory accountDirectory;

	PersonRefs(AccountDirectory accountDirectory) {
		this.accountDirectory = accountDirectory;
	}

	PersonRefResponse of(UUID accountId) {
		return of(List.of(accountId)).get(accountId);
	}

	Map<UUID, PersonRefResponse> of(Collection<UUID> accountIds) {
		Map<UUID, PersonName> people = accountDirectory.namesOf(accountIds);
		return accountIds.stream()
			.distinct()
			.collect(Collectors.toMap(Function.identity(), id -> ref(id, people.get(id))));
	}

	private static PersonRefResponse ref(UUID accountId, PersonName person) {
		return new PersonRefResponse(accountId.toString(), person == null ? MISSING_NAME : person.fullName());
	}

}
