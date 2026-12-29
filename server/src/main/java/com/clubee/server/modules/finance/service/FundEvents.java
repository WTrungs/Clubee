package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.finance.api.EventFundSource;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.dto.CoHostClubRefResponse;
import com.clubee.server.modules.finance.entity.Fund;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FundEvents {

	private static final String GENERAL_FUND_NAME = "Quỹ chung";

	private static final String MISSING_EVENT = "sự kiện";

	private static final String MISSING_CLUB = "CLB";

	private final EventFundSource source;

	private final ClubQuery clubQuery;

	Optional<FundEvent> eventOf(Fund fund) {
		return fund.isGeneral() ? Optional.empty() : source.find(List.of(fund.getEventId())).stream().findFirst();
	}

	Map<UUID, FundEvent> eventsOf(Collection<Fund> funds) {
		Set<UUID> eventIds = funds.stream()
			.filter(fund -> !fund.isGeneral())
			.map(Fund::getEventId)
			.collect(Collectors.toSet());
		return eventIds.isEmpty() ? Map.of() : source.find(eventIds).stream()
			.collect(Collectors.toMap(FundEvent::id, Function.identity()));
	}

	String nameOf(Fund fund) {
		return nameOf(fund, eventOf(fund).orElse(null));
	}

	Map<UUID, String> namesOf(Collection<Fund> funds) {
		Map<UUID, FundEvent> events = eventsOf(funds);
		return funds.stream()
			.collect(Collectors.toMap(Fund::getId,
				fund -> nameOf(fund, fund.isGeneral() ? null : events.get(fund.getEventId()))));
	}

	boolean refundOnly(Fund fund) {
		return refundOnly(fund, eventOf(fund).orElse(null));
	}

	List<CoHostClubRefResponse> coHostsOf(Fund fund) {
		List<UUID> clubIds = fund.isGeneral() ? List.of() : source.coHostClubIdsOf(fund.getEventId());
		if (clubIds.isEmpty()) {
			return List.of();
		}
		Map<UUID, String> names = clubQuery.namesOf(clubIds);
		return clubIds.stream()
			.map(id -> new CoHostClubRefResponse(id, names.getOrDefault(id, MISSING_CLUB)))
			.toList();
	}

	static String nameOf(Fund fund, FundEvent event) {
		return fund.isGeneral() ? GENERAL_FUND_NAME : "Quỹ " + (event == null ? MISSING_EVENT : event.name());
	}

	static boolean refundOnly(Fund fund, FundEvent event) {
		return fund.isOpen() && event != null && event.cancelled();
	}

}
