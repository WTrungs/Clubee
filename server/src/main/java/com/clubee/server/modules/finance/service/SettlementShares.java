package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.finance.dto.CoHostClubRefResponse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

final class SettlementShares {

	private static final int NOTE_MAX = 200;

	private SettlementShares() {
	}

	record Share(CoHostClubRefResponse club, long amount, String note) {
	}

	static List<Share> parse(JsonNode shares, List<CoHostClubRefResponse> coHosts) {
		if (shares == null || shares.isNull() || shares.isMissingNode()) {
			return List.of();
		}
		FieldErrors errors = new FieldErrors();
		errors.addIf(!shares.isArray(), "shares", "validation.finance.shares.invalid").throwIfAny();
		Map<UUID, CoHostClubRefResponse> allowed = coHosts.stream()
			.collect(Collectors.toMap(CoHostClubRefResponse::id, Function.identity()));
		List<Share> parsed = new ArrayList<>();
		Set<UUID> seen = new HashSet<>();
		for (int index = 0; index < shares.size(); index++) {
			JsonNode share = shares.get(index);
			String prefix = "shares[" + index + "].";
			Optional<CoHostClubRefResponse> club = Inputs.uuid(textOf(share.path("clubId"))).map(allowed::get);
			errors.addIf(club.isEmpty(), prefix + "clubId", "validation.finance.shares.club");
			errors.addIf(club.isPresent() && !seen.add(club.get().id()), prefix + "clubId",
				"validation.finance.shares.duplicate");
			JsonNode amount = share.path("amount");
			boolean validAmount = amount.isIntegralNumber() && amount.canConvertToLong() && amount.longValue() > 0;
			errors.addIf(!validAmount, prefix + "amount", "validation.finance.shares.amount");
			String note = Inputs.trim(textOf(share.path("note")));
			errors.addIf(!Inputs.lengthBetween(note, 0, NOTE_MAX), prefix + "note", "validation.finance.shares.note");
			if (errors.isEmpty()) {
				parsed.add(new Share(club.orElseThrow(), amount.longValue(), note));
			}
		}
		errors.throwIfAny();
		return parsed;
	}

	static void requireWithin(List<Share> shares, long balance) {
		long total = 0;
		for (Share share : shares) {
			total = share.amount() > Long.MAX_VALUE - total ? Long.MAX_VALUE : total + share.amount();
		}
		if (total > balance) {
			throw new BusinessException(ErrorCode.SHARE_EXCEEDS_BALANCE, Money.format(total), Money.format(balance))
				.withFieldError("shares", "Số dư còn " + Money.format(balance) + ".");
		}
	}

	private static String textOf(JsonNode node) {
		return node.isString() ? node.stringValue() : null;
	}

}
