package com.clubee.server.modules.asset.repository;

import com.clubee.server.modules.asset.entity.AssetIncidentPhoto;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AssetIncidentPhotoRepository extends Repository<AssetIncidentPhoto, UUID> {

	AssetIncidentPhoto save(AssetIncidentPhoto photo);

	Optional<AssetIncidentPhoto> findByIdAndClubId(UUID id, UUID clubId);

	List<AssetIncidentPhoto> findByIdInAndClubIdAndUploadedByAndIncidentIdIsNull(
		Collection<UUID> ids, UUID clubId, UUID uploadedBy);

	List<AssetIncidentPhoto> findByIncidentIdInOrderByCreatedAtAscIdAsc(Collection<UUID> incidentIds);

}
