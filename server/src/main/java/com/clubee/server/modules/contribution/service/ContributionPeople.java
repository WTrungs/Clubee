package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import java.text.Collator;
import java.util.Collection;
import java.util.Locale;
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
class ContributionPeople {

	static final String MISSING_PERSON = "Người dùng không còn tồn tại";

	private final AccountDirectory accountDirectory;

	Map<UUID, PersonRefResponse> of(Collection<UUID> accountIds) {
		Set<UUID> ids = accountIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
		Map<UUID, PersonName> names = ids.isEmpty() ? Map.of() : accountDirectory.namesOf(ids);
		return ids.stream().collect(Collectors.toMap(Function.identity(), id -> {
			PersonName name = names.get(id);
			return new PersonRefResponse(id, name == null ? MISSING_PERSON : name.fullName());
		}));
	}

	static Collator nameOrder() {
		return Collator.getInstance(Locale.of("vi"));
	}

}
