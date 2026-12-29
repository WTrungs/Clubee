package com.clubee.server.modules.document.repository;

import com.clubee.server.modules.document.entity.ClubDocument;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ClubDocumentRepository extends Repository<ClubDocument, UUID> {

	ClubDocument save(ClubDocument document);

	ClubDocument saveAndFlush(ClubDocument document);

	List<ClubDocument> findByClubIdAndTermId(UUID clubId, UUID termId);

	Optional<ClubDocument> findByIdAndClubId(UUID id, UUID clubId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT d FROM ClubDocument d WHERE d.id = :id AND d.clubId = :clubId")
	Optional<ClubDocument> findByIdAndClubIdForUpdate(@Param("id") UUID id, @Param("clubId") UUID clubId);

	List<ClubDocument> findByClubIdOrderByUploadedAtDescIdDesc(UUID clubId);

}
