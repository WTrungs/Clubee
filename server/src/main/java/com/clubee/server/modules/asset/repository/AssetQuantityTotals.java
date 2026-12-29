package com.clubee.server.modules.asset.repository;

public record AssetQuantityTotals(Long assetCount, Long good, Long damaged, Long lost, Long disposed,
	Long heldValue) {
}
