package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RosterPeople {

	private final AccountDirectory accounts;

	Map<UUID, PersonRefResponse> of(Collection<UUID> accountIds) {
		Set<UUID> ids = accountIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
		Map<UUID, PersonName> names = ids.isEmpty() ? Map.of() : accounts.namesOf(ids);
		return ids.stream().collect(Collectors.toMap(Function.identity(), id -> new PersonRefResponse(id,
			names.containsKey(id) ? names.get(id).fullName() : MemberContext.UNKNOWN_PERSON)));
	}

	PersonRefResponse of(UUID accountId) {
		return of(Set.of(accountId)).get(accountId);
	}

}
