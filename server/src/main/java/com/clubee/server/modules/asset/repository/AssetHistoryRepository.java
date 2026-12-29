package com.clubee.server.modules.asset.repository;

import com.clubee.server.modules.asset.entity.AssetHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AssetHistoryRepository extends Repository<AssetHistory, UUID> {

	AssetHistory save(AssetHistory entry);

	List<AssetHistory> findByAssetIdOrderByOccurredAtDescIdDesc(UUID assetId);

}
