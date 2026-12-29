package com.clubee.server.modules.document.repository;

import com.clubee.server.modules.document.entity.DocumentTag;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DocumentTagRepository extends Repository<DocumentTag, UUID> {

	DocumentTag save(DocumentTag tag);

	List<DocumentTag> findByDocumentIdOrderByTagAsc(UUID documentId);

	List<DocumentTag> findByDocumentIdInOrderByTagAsc(Collection<UUID> documentIds);

}
