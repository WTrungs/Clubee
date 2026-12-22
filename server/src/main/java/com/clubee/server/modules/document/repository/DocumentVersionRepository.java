package com.clubee.server.modules.document.repository;

import com.clubee.server.modules.document.entity.DocumentVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DocumentVersionRepository extends Repository<DocumentVersion, UUID> {

	DocumentVersion save(DocumentVersion version);

	List<DocumentVersion> findByDocumentIdOrderByVersionNumberDesc(UUID documentId);

	Optional<DocumentVersion> findByDocumentIdAndVersionNumber(UUID documentId, int versionNumber);

}
