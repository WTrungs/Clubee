package com.clubee.server.modules.asset.repository;

import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AssetRepository extends Repository<Asset, UUID> {

	Asset save(Asset asset);

	List<Asset> findByClubId(UUID clubId);

	Optional<Asset> findByIdAndClubId(UUID id, UUID clubId);

	List<Asset> findByIdIn(Collection<UUID> ids);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT a FROM Asset a WHERE a.id = :id AND a.clubId = :clubId")
	Optional<Asset> findByIdAndClubIdForUpdate(@Param("id") UUID id, @Param("clubId") UUID clubId);

	@Query("""
		SELECT a FROM Asset a
		WHERE a.clubId = :clubId
			AND (:category IS NULL OR a.category = :category)
			AND (:keyword = '' OR a.searchText LIKE CONCAT('%', :keyword, '%'))
		ORDER BY a.name ASC, a.id ASC
		""")
	Page<Asset> search(
		@Param("clubId") UUID clubId,
		@Param("category") AssetCategory category,
		@Param("keyword") String keyword,
		Pageable pageable);

}
