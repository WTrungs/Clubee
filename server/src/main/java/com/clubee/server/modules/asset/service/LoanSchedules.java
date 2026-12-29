package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class LoanSchedules {

	private final AssetRepository assetRepository;

	private final AssetLoanRepository loanRepository;

	private final Clock clock;

	LoanSchedule of(Asset asset) {
		return ofAll(List.of(asset)).get(asset.getId());
	}

	Map<UUID, LoanSchedule> ofIds(Collection<UUID> assetIds) {
		return assetIds.isEmpty() ? Map.of() : ofAll(assetRepository.findByIdIn(assetIds));
	}

	Map<UUID, LoanSchedule> ofAll(Collection<Asset> assets) {
		if (assets.isEmpty()) {
			return Map.of();
		}
		LocalDate today = LocalDate.now(clock);
		List<UUID> assetIds = assets.stream().map(Asset::getId).toList();
		Map<UUID, List<AssetLoan>> loans = loanRepository.findActiveByAssetIds(assetIds).stream()
			.collect(Collectors.groupingBy(AssetLoan::getAssetId));
		return assets.stream().collect(Collectors.toMap(Asset::getId, asset -> new LoanSchedule(
			asset.getGoodQty(), loans.getOrDefault(asset.getId(), List.of()), today)));
	}

}
